package com.fitvenue.order.service;

import com.alibaba.csp.sentinel.annotation.SentinelResource;
import com.alibaba.csp.sentinel.slots.block.BlockException;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.fitvenue.common.constant.MqConstants;
import com.fitvenue.common.constant.RedisKeyConstants;
import com.fitvenue.common.exception.BusinessException;
import com.fitvenue.common.msg.CouponClaimedMsg;
import com.fitvenue.common.result.ErrorCode;
import com.fitvenue.order.entity.CouponTemplate;
import com.fitvenue.order.entity.UserCoupon;
import com.fitvenue.order.mapper.CouponTemplateMapper;
import com.fitvenue.order.mapper.UserCouponMapper;
import com.fitvenue.order.vo.CouponTemplateVO;
import com.fitvenue.order.vo.UserCouponVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.rocketmq.spring.core.RocketMQTemplate;
import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 优惠券服务：领券秒杀
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CouponService {

    private final CouponTemplateMapper templateMapper;
    private final UserCouponMapper userCouponMapper;
    private final StringRedisTemplate redisTemplate;
    private final RocketMQTemplate rocketMQTemplate;

    /**
     * 领券 Lua 脚本：类路径 lua/coupon_claim.lua（线程安全不可变单例）
     */
    private final DefaultRedisScript<Long> claimScript = createClaimScript();

    private static DefaultRedisScript<Long> createClaimScript() {
        DefaultRedisScript<Long> script = new DefaultRedisScript<>();
        script.setLocation(new ClassPathResource("lua/coupon_claim.lua"));
        script.setResultType(Long.class);
        return script;
    }

    /**
     * 领券中心
     */
    public List<CouponTemplateVO> listTemplates() {
        List<CouponTemplate> templates = templateMapper.selectList(new LambdaQueryWrapper<CouponTemplate>()
                .eq(CouponTemplate::getStatus, 1)
                .ge(CouponTemplate::getEndTime, LocalDateTime.now())
                .orderByDesc(CouponTemplate::getId));
        return templates.stream().map(t -> {
            CouponTemplateVO vo = new CouponTemplateVO();
            vo.setId(t.getId());
            vo.setTitle(t.getTitle());
            vo.setType(t.getType());
            vo.setThresholdCents(t.getThresholdCents());
            vo.setDiscountCents(t.getDiscountCents());
            vo.setDiscountRate(t.getDiscountRate());
            vo.setStartTime(t.getStartTime());
            vo.setEndTime(t.getEndTime());
            vo.setRemainStock(getRemainStock(t));
            vo.setTotalStock(t.getTotalStock());
            return vo;
        }).collect(Collectors.toList());
    }

    /**
     * 读 Redis 剩余库存，未预热时用 DB 值回填
     */
    private Integer getRemainStock(CouponTemplate template) {
        String key = String.format(RedisKeyConstants.COUPON_STOCK, template.getId());
        try {
            String cached = redisTemplate.opsForValue().get(key);
            if (cached != null) {
                return Integer.valueOf(cached);
            }
            redisTemplate.opsForValue().setIfAbsent(key, String.valueOf(template.getRemainStock()));
        } catch (Exception e) {
            log.warn("读取/预热优惠券库存缓存失败 templateId={}", template.getId(), e);
        }
        return template.getRemainStock();
    }

    /**
     * 领券秒杀：Lua 原子完成"去重+扣库存"，成功后发 MQ 异步落库（削峰），接口立即返回
     */
    @SentinelResource(value = "claimCoupon", blockHandler = "claimBlockHandler")
    public void claim(Long templateId, Long userId) {
        CouponTemplate template = templateMapper.selectById(templateId);
        if (template == null || !Integer.valueOf(1).equals(template.getStatus())) {
            throw new BusinessException(ErrorCode.COUPON_NOT_FOUND);
        }
        LocalDateTime now = LocalDateTime.now();
        if (template.getStartTime() != null && now.isBefore(template.getStartTime())) {
            throw new BusinessException(ErrorCode.COUPON_NOT_FOUND, "活动尚未开始");
        }
        if (template.getEndTime() == null || now.isAfter(template.getEndTime())) {
            throw new BusinessException(ErrorCode.COUPON_EXPIRED, "活动已结束");
        }
        // 预热库存键：未预热时 Lua 返回 -2，这里主动预热减少"活动刚开始抢不到"的误伤
        getRemainStock(template);
        // 去重键 TTL 取"距活动结束"且至少 60s：活动结束后键自动清理，无需手动回收
        long ttlSeconds = Math.max(60, Duration.between(now, template.getEndTime()).getSeconds());
        String stockKey = String.format(RedisKeyConstants.COUPON_STOCK, templateId);
        String userKey = String.format(RedisKeyConstants.COUPON_USER, templateId, userId);
        Long result = redisTemplate.execute(claimScript, List.of(stockKey, userKey), String.valueOf(ttlSeconds));
        if (result == null) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "领取失败，请重试");
        }
        switch (result.intValue()) {
            case 1 -> {
                try {
                    // MQ 异步落库：把 DB 写从秒杀路径剥离（削峰），用户侧立即得到受理成功
                    rocketMQTemplate.syncSend(MqConstants.TOPIC_COUPON_CLAIMED, new CouponClaimedMsg(templateId, userId));
                } catch (Exception e) {
                    // 补偿：消息发送失败时回滚 Redis 预扣（库存 +1、删去重键），否则用户会被"已领取"卡死却拿不到券
                    log.error("领券消息发送失败，回滚 Redis 预扣 templateId={} userId={}", templateId, userId, e);
                    try {
                        redisTemplate.delete(userKey);
                        redisTemplate.opsForValue().increment(stockKey);
                    } catch (Exception rollbackEx) {
                        log.error("领券补偿回滚 Redis 失败 templateId={} userId={}", templateId, userId, rollbackEx);
                    }
                    throw new BusinessException(ErrorCode.SYSTEM_ERROR, "领取失败，请重试");
                }
                log.info("领券受理成功 templateId={} userId={}", templateId, userId);
            }
            case 0 -> throw new BusinessException(ErrorCode.COUPON_STOCK_EMPTY);
            case -1 -> throw new BusinessException(ErrorCode.COUPON_ALREADY_CLAIMED);
            default -> throw new BusinessException(ErrorCode.SYSTEM_ERROR, "活动库存加载中，请稍后再试");
        }
    }

    /**
     * 消费领券消息：落库（唯一键 template_id+user_id 兜底防重）+ 扣 DB 库存
     * 消费幂等手段：DB 唯一键（uk_template_user）——重复/并发消息 insert 冲突即视为已处理
     */
    @Transactional(rollbackFor = Exception.class)
    public void onClaimed(Long templateId, Long userId) {
        UserCoupon coupon = new UserCoupon();
        coupon.setTemplateId(templateId);
        coupon.setUserId(userId);
        coupon.setStatus(UserCoupon.STATUS_UNUSED);
        coupon.setReceivedAt(LocalDateTime.now());
        try {
            userCouponMapper.insert(coupon);
        } catch (DuplicateKeyException e) {
            // 并发/重复消息兜底：唯一键冲突视为已领取
            log.warn("重复领券消息，忽略 templateId={} userId={}", templateId, userId);
            return;
        }
        int rows = templateMapper.update(null, new LambdaUpdateWrapper<CouponTemplate>()
                .eq(CouponTemplate::getId, templateId)
                .gt(CouponTemplate::getRemainStock, 0)
                .setSql("remain_stock = remain_stock - 1"));
        if (rows == 0) {
            // Redis 预扣与 DB 最终一致性的对账由 CouponStockReconcileJob 处理
            log.error("券 DB 库存扣减失败（Redis/DB 不一致） templateId={} userId={}", templateId, userId);
        }
    }

    /**
     * 我的优惠券：全部状态（含已使用/已过期），带模板信息便于前端直接展示
     */
    public List<UserCouponVO> mine(Long userId) {
        List<UserCoupon> coupons = userCouponMapper.selectList(new LambdaQueryWrapper<UserCoupon>()
                .eq(UserCoupon::getUserId, userId)
                .orderByDesc(UserCoupon::getId));
        return toVOs(coupons, null);
    }

    /**
     * 下单时可用券列表 + 最优推荐（优惠金额最大者）
     */
    public List<UserCouponVO> usable(Long userId, long totalCents) {
        List<UserCoupon> coupons = userCouponMapper.selectList(new LambdaQueryWrapper<UserCoupon>()
                .eq(UserCoupon::getUserId, userId)
                .eq(UserCoupon::getStatus, UserCoupon.STATUS_UNUSED));
        if (coupons.isEmpty()) {
            return List.of();
        }
        LocalDateTime now = LocalDateTime.now();
        List<UserCouponVO> vos = toVOs(coupons, totalCents).stream()
                .filter(vo -> vo.getMatchedDiscountCents() != null
                        && vo.getMatchedDiscountCents() > 0)
                .filter(vo -> vo.getStartTime() == null || !now.isBefore(vo.getStartTime()))
                .filter(vo -> vo.getEndTime() == null || !vo.getEndTime().isBefore(now))
                .sorted(Comparator.comparing(UserCouponVO::getMatchedDiscountCents).reversed()).toList();
        if (!vos.isEmpty()) {
            vos.get(0).setBest(true);
        }
        return vos;
    }

    /**
     * UserCoupon → UserCouponVO 批量转换：一次性批量查模板映射，避免循环内单查（N+1）
     */
    private List<UserCouponVO> toVOs(List<UserCoupon> coupons, Long totalCents) {
        if (coupons == null || coupons.isEmpty()) {
            return List.of();
        }
        List<Long> templateIds = coupons.stream().map(UserCoupon::getTemplateId).distinct().toList();
        Map<Long, CouponTemplate> templates = templateMapper.selectBatchIds(templateIds).stream()
                .collect(Collectors.toMap(CouponTemplate::getId, Function.identity()));
        List<UserCouponVO> result = new ArrayList<>();
        for (UserCoupon coupon : coupons) {
            CouponTemplate t = templates.get(coupon.getTemplateId());
            if (t == null) {
                continue;
            }
            UserCouponVO vo = new UserCouponVO();
            vo.setId(coupon.getId());
            vo.setTemplateId(coupon.getTemplateId());
            vo.setTitle(t.getTitle());
            vo.setType(t.getType());
            vo.setThresholdCents(t.getThresholdCents());
            vo.setDiscountCents(t.getDiscountCents());
            vo.setDiscountRate(t.getDiscountRate());
            vo.setStatus(coupon.getStatus());
            vo.setReceivedAt(coupon.getReceivedAt());
            vo.setUsedAt(coupon.getUsedAt());
            vo.setStartTime(t.getStartTime());
            vo.setEndTime(t.getEndTime());
            if (totalCents != null) {
                vo.setMatchedDiscountCents(CouponDiscountCalculator.calc(t, totalCents));
            }
            result.add(vo);
        }
        return result;
    }

    /**
     * 下单锁定优惠券：CAS 0未使用 → 3已锁定（防止同一张券并发下多单）
     */
    public long freezeCoupon(Long couponId, Long userId, long totalCents) {
        UserCoupon coupon = userCouponMapper.selectById(couponId);
        if (coupon == null || !Objects.equals(coupon.getUserId(), userId)) {
            throw new BusinessException(ErrorCode.COUPON_NOT_FOUND);
        }
        CouponTemplate template = templateMapper.selectById(coupon.getTemplateId());
        if (template == null || !Integer.valueOf(1).equals(template.getStatus())) {
            throw new BusinessException(ErrorCode.COUPON_NOT_FOUND);
        }
        LocalDateTime now = LocalDateTime.now();
        if (template.getStartTime() != null && now.isBefore(template.getStartTime())) {
            throw new BusinessException(ErrorCode.COUPON_NOT_FOUND, "优惠券尚未生效");
        }
        if (template.getEndTime() != null && now.isAfter(template.getEndTime())) {
            throw new BusinessException(ErrorCode.COUPON_EXPIRED);
        }
        // 先算优惠再锁定：未达门槛/0 元优惠直接失败，避免"锁了券却没省到钱"的无效占用
        long discount = CouponDiscountCalculator.calc(template, totalCents);
        if (discount <= 0) {
            throw new BusinessException(ErrorCode.COUPON_THRESHOLD_NOT_MET);
        }
        // CAS 锁定：WHERE status=0，并发下单同一张券只有第一个成功，其余 0 行报"已被占用"
        int rows = userCouponMapper.update(null, new LambdaUpdateWrapper<UserCoupon>()
                .eq(UserCoupon::getId, couponId)
                .eq(UserCoupon::getStatus, UserCoupon.STATUS_UNUSED)
                .set(UserCoupon::getStatus, UserCoupon.STATUS_LOCKED)
                .set(UserCoupon::getUpdatedAt, now));
        if (rows == 0) {
            throw new BusinessException(ErrorCode.COUPON_USED, "优惠券已被占用或使用");
        }
        return discount;
    }

    /**
     * 关单/取消时退回优惠券：3已锁定 → 0未使用
     */
    public void returnCoupon(Long couponId) {
        if (couponId == null) {
            return;
        }
        userCouponMapper.update(null, new LambdaUpdateWrapper<UserCoupon>()
                .eq(UserCoupon::getId, couponId)
                .eq(UserCoupon::getStatus, UserCoupon.STATUS_LOCKED)
                .set(UserCoupon::getStatus, UserCoupon.STATUS_UNUSED)
                .set(UserCoupon::getUsedOrderNo, null)
                .set(UserCoupon::getUpdatedAt, LocalDateTime.now()));
        log.info("优惠券已退回 couponId={}", couponId);
    }

    /**
     * 支付成功核销优惠券：3已锁定 → 1已使用
     */
    public void useCoupon(Long couponId, String orderNo) {
        if (couponId == null) {
            return;
        }
        LocalDateTime now = LocalDateTime.now();
        int rows = userCouponMapper.update(null, new LambdaUpdateWrapper<UserCoupon>()
                .eq(UserCoupon::getId, couponId)
                .eq(UserCoupon::getStatus, UserCoupon.STATUS_LOCKED)
                .set(UserCoupon::getStatus, UserCoupon.STATUS_USED)
                .set(UserCoupon::getUsedOrderNo, orderNo)
                .set(UserCoupon::getUsedAt, now)
                .set(UserCoupon::getUpdatedAt, now));
        if (rows == 0) {
            // 券在支付临界期被并发路径动过：静默通过会让用户白嫖折扣且券可再用——必须显式失败
            log.error("券核销 CAS 失败 couponId={} orderNo={}", couponId, orderNo);
            throw new BusinessException(ErrorCode.COUPON_USED);
        }
    }

    /**
     * Sentinel 限流兜底
     */
    public void claimBlockHandler(Long templateId, Long userId, BlockException e) {
        log.warn("领券接口触发限流 templateId={} userId={}", templateId, userId);
        throw new BusinessException(ErrorCode.TOO_MANY_REQUESTS);
    }

    /**
     * 过期券批量标记（对账任务调用）：活动已结束模板下的"未使用"券批量置为已过期（0→2）
     */
    public void expireStaleCoupons() {
        LocalDateTime now = LocalDateTime.now();
        List<CouponTemplate> ended = templateMapper.selectList(new LambdaQueryWrapper<CouponTemplate>()
                .lt(CouponTemplate::getEndTime, now));
        if (ended.isEmpty()) {
            return;
        }
        userCouponMapper.update(null, new LambdaUpdateWrapper<UserCoupon>()
                .in(UserCoupon::getTemplateId, ended.stream().map(CouponTemplate::getId).toList())
                .eq(UserCoupon::getStatus, UserCoupon.STATUS_UNUSED)
                .set(UserCoupon::getStatus, UserCoupon.STATUS_EXPIRED)
                .set(UserCoupon::getUpdatedAt, now));
    }
}














