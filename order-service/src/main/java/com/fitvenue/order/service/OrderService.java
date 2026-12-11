package com.fitvenue.order.service;

import cn.hutool.core.util.RandomUtil;
import com.alibaba.csp.sentinel.slots.block.BlockException;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fitvenue.api.dto.AdjustCreditDTO;
import com.fitvenue.api.dto.LockSlotsDTO;
import com.fitvenue.api.dto.SlotDTO;
import com.fitvenue.api.dto.UserDTO;
import com.fitvenue.api.dto.VenueDTO;
import com.fitvenue.api.feign.UserClient;
import com.fitvenue.api.feign.VenueClient;
import com.fitvenue.common.constant.MqConstants;
import com.fitvenue.common.constant.RedisKeyConstants;
import com.fitvenue.common.context.UserContext;
import com.fitvenue.common.exception.BusinessException;
import com.fitvenue.common.msg.OrderDelayCloseMsg;
import com.fitvenue.common.msg.OrderPaidMsg;
import com.fitvenue.common.result.ErrorCode;
import com.fitvenue.common.result.PageResult;
import com.fitvenue.common.util.JsonUtils;
import com.fitvenue.order.dto.CreateOrderDTO;
import com.fitvenue.order.dto.JoinGroupDTO;
import com.fitvenue.order.entity.BookingGroup;
import com.fitvenue.order.entity.Order;
import com.fitvenue.order.entity.OrderItem;
import com.fitvenue.order.entity.PaymentRecord;
import com.fitvenue.order.mapper.OrderItemMapper;
import com.fitvenue.order.mapper.OrderMapper;
import com.fitvenue.order.mapper.PaymentRecordMapper;
import com.fitvenue.order.vo.OrderCreateVO;
import com.fitvenue.order.vo.OrderItemVO;
import com.fitvenue.order.vo.OrderVO;
import com.alibaba.csp.sentinel.annotation.SentinelResource;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.rocketmq.spring.core.RocketMQTemplate;
import org.apache.seata.spring.annotation.GlobalTransactional;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * 订单服务：核心交易链路。
 * 下单 = 幂等键 + 用户互斥锁 + 价格快照 + 券锁定 + Seata 全局事务（订单/明细/团 本地写 + Feign 锁位远程分支）+ 延迟关单消息。
 * 支付/取消/关单/核销 = Redisson 订单号互斥锁 + 编程式事务 + 状态机 CAS，保证并发下只有一个操作能推进状态。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class OrderService {

    private final OrderMapper orderMapper;
    private final OrderItemMapper orderItemMapper;
    private final PaymentRecordMapper paymentRecordMapper;
    private final CouponService couponService;
    private final GroupService groupService;
    private final VenueClient venueClient;
    private final UserClient userClient;
    private final RedissonClient redissonClient;
    private final StringRedisTemplate redisTemplate;
    private final RocketMQTemplate rocketMQTemplate;
    private final TransactionTemplate transactionTemplate;

    /**
     * 支付超时时间（分钟），超时未支付自动关单；同时决定延迟关单消息的投递延时
     */
    @Value("${fitvenue.order.pay-timeout-minutes:15}")
    private int payTimeoutMinutes;

    /**
     * 下单（直订/发起拼场）。Seata @GlobalTransactional：
     * 本地分支（订单+明细+团）与远程分支（venue 锁位）任一失败整体回滚；
     * Redis 锁位不受 Seata 管理，回滚后的孤儿锁靠 35min TTL + venue 对账任务自愈。
     */
    @GlobalTransactional(rollbackFor = Exception.class)
    @SentinelResource(value = "createOrder", blockHandler = "createOrderBlockHandler")
    public OrderCreateVO createOrder(CreateOrderDTO dto) {
        Long userId = UserContext.getUserId();
        if (dto.getType() != Order.TYPE_DIRECT && dto.getType() != Order.TYPE_GROUP) {
            throw new BusinessException(ErrorCode.PARAM_ERROR, "订单类型不正确");
        }

        // 1. 幂等：同一 requestId 只受理一次（前端防重复提交的第一道防线）
        String idempotentKey = String.format(RedisKeyConstants.ORDER_IDEMPOTENT, dto.getRequestId());
        Boolean first = redisTemplate.opsForValue().setIfAbsent(idempotentKey, "1", Duration.ofMinutes(10));
        if (!Boolean.TRUE.equals(first)) {
            throw new BusinessException(ErrorCode.ORDER_DUPLICATE);
        }

        //  2. 用户互斥锁：防手抖双击（第二道防线），等待 3s。
        RLock userLock = redissonClient.getLock(String.format(RedisKeyConstants.ORDER_USER_LOCK, userId));
        boolean locked = false;
        try {
            locked = userLock.tryLock(3, 65, TimeUnit.SECONDS);
            if (!locked) {
                throw new BusinessException(ErrorCode.ORDER_DUPLICATE);
            }
            return createOrderInLock(dto, userId);
        } catch (InterruptedException e) {
            // 响应中断标准姿势：恢复中断标记后以业务异常结束，让上层统一处理
            Thread.currentThread().interrupt();
            throw new BusinessException(ErrorCode.SYSTEM_ERROR);
        } finally {
            unlockQuietly(userLock, locked);
        }
    }

    /**
     * 下单主体，必须在持有用户锁的前提下调用。
     */
    private OrderCreateVO createOrderInLock(CreateOrderDTO dto, Long userId) {
        // 3. 时段价格快照与校验（去重、单一价格源是 venue 的时段行）。
        List<Long> uniqueSlotIds = dto.getSlotIds().stream().distinct().toList();
        if (uniqueSlotIds.size() != dto.getSlotIds().size()) {
            throw new BusinessException(ErrorCode.PARAM_ERROR, "请勿重复选择相同时段");
        }
        List<SlotDTO> rawSlots = JsonUtils.getData(venueClient.listSlots(uniqueSlotIds));
        if (rawSlots == null || rawSlots.size() != uniqueSlotIds.size()) {
            throw new BusinessException(ErrorCode.SLOT_NOT_FOUND);
        }
        List<SlotDTO> slots = new ArrayList<>(rawSlots);
        Long venueId = slots.get(0).getVenueId();
        LocalDate today = LocalDate.now();
        LocalTime nowTime = LocalTime.now();
        long total = 0;
        for (SlotDTO slot : slots) {
            if (!venueId.equals(slot.getVenueId())) {
                throw new BusinessException(ErrorCode.PARAM_ERROR, "只能预约同一场馆的时段");
            }
            if (slot.getSlotDate() == null || slot.getSlotDate().isBefore(today)) {
                throw new BusinessException(ErrorCode.SLOT_EXPIRED);
            }
            if (slot.getSlotDate().isEqual(today)
                    && (slot.getStartTime() == null || !slot.getStartTime().isAfter(nowTime))) {
                throw new BusinessException(ErrorCode.SLOT_EXPIRED);
            }
            if (slot.getStatus() == null || slot.getStatus() != 0) {
                throw new BusinessException(ErrorCode.SLOT_CONFLICT);
            }
            total += slot.getPriceCents();
        }
        // 按日期+开始时间排序：保证订单快照的首末时段语义正确
        slots.sort(Comparator.comparing(SlotDTO::getSlotDate).thenComparing(SlotDTO::getStartTime));
        VenueDTO venue = JsonUtils.getData(venueClient.getVenue(venueId));
        if (venue == null || venue.getStatus() == null || venue.getStatus() != 1) {
            throw new BusinessException(ErrorCode.VENUE_CLOSED);
        }

        // 4. 拼场：信用分风控 + AA 份额计算（发起人承担均摊余数）
        long payBase;
        if (dto.getType() == Order.TYPE_GROUP) {
            Integer needNum = dto.getNeedNum();
            if (needNum == null || needNum < 2 || needNum > 20) {
                throw new BusinessException(ErrorCode.PARAM_ERROR, "成团人数须在 2-20 人之间");
            }
            UserDTO user = JsonUtils.getData(userClient.getUser(userId));
            if (user == null || user.getCreditScore() == null || user.getCreditScore() < 60) {
                throw new BusinessException(ErrorCode.CREDIT_TOO_LOW);
            }
            long share = total / needNum;
            payBase = total - share * (needNum - 1);
        } else {
            payBase = total;
        }

        // 5-6. 构建订单、锁券与落库纳入同一本地事务分支，保证锁券与写单原子性
        Long couponId = dto.getCouponId();
        Order order = new Order();
        order.setOrderNo("FV" + IdWorker.getIdStr());
        order.setUserId(userId);
        order.setVenueId(venueId);
        order.setVenueName(venue.getName());
        order.setType(dto.getType());
        order.setStatus(Order.STATUS_UNPAID);
        order.setTotalAmountCents(total);
        order.setCouponId(couponId);
        order.setSlotCount(slots.size());
        order.setSlotDate(slots.get(0).getSlotDate());
        order.setStartTime(slots.get(0).getStartTime());
        order.setEndTime(slots.get(slots.size() - 1).getEndTime());
        order.setPayTimeoutAt(LocalDateTime.now().plusMinutes(payTimeoutMinutes));
        transactionTemplate.executeWithoutResult(transactionStatus -> {
            long discount = couponId == null ? 0L : couponService.freezeCoupon(couponId, userId, payBase);
            long payAmount = Math.max(0L, payBase - discount);
            order.setDiscountAmountCents(discount);
            order.setPayAmountCents(payAmount);
            orderMapper.insert(order);
            for (SlotDTO slot : slots) {
                OrderItem item = new OrderItem();
                item.setOrderNo(order.getOrderNo());
                item.setSlotId(slot.getId());
                item.setCourtId(slot.getCourtId());
                item.setCourtName(slot.getCourtName());
                item.setSlotDate(slot.getSlotDate());
                item.setStartTime(slot.getStartTime());
                item.setEndTime(slot.getEndTime());
                item.setPriceCents(slot.getPriceCents());
                orderItemMapper.insert(item);
            }

            if (dto.getType() == Order.TYPE_GROUP) {
                groupService.createGroupForOrder(order, dto);
            }

            runAfterCommit(() -> {
                try {
                    rocketMQTemplate.syncSendDelayTimeMills(MqConstants.TOPIC_ORDER_DELAY_CLOSE,
                            new OrderDelayCloseMsg(order.getOrderNo()), payTimeoutMinutes * 60_000L);
                } catch (Exception e) {
                    log.error("延迟关单消息发送失败（orderTimeoutJob 将兜底）orderNo={}", order.getOrderNo(), e);
                }
            });
        });

        // 7. 远程分支：Lua 预扣 + DB CAS 锁位（失败抛异常触发全局回滚）。
        LockSlotsDTO lockDTO = new LockSlotsDTO();
        lockDTO.setOrderNo(order.getOrderNo());
        lockDTO.setUserId(userId);
        lockDTO.setSlotIds(uniqueSlotIds);
        JsonUtils.getData(venueClient.lockSlots(lockDTO));

        log.info("下单成功 orderNo={} userId={} type={} total={} discount={} payAmount={} slots={}",
                order.getOrderNo(), userId, dto.getType(), total, order.getDiscountAmountCents(),
                order.getPayAmountCents(), slots.size());

        OrderCreateVO vo = new OrderCreateVO();
        vo.setOrderNo(order.getOrderNo());
        vo.setPayAmountCents(order.getPayAmountCents());
        vo.setPayTimeoutMs(payTimeoutMinutes * 60_000L);
        return vo;
    }

    /**
     * 模拟支付：Redisson 订单锁互斥（支付/取消/关单共用一把锁）
     */
    public void pay(String orderNo) {
        Long userId = UserContext.getUserId();
        RLock lock = redissonClient.getLock(String.format(RedisKeyConstants.ORDER_NO_LOCK, orderNo));
        boolean locked = false;
        try {
            locked = lock.tryLock(3, 65, TimeUnit.SECONDS);
            if (!locked) {
                throw new BusinessException(ErrorCode.SYSTEM_ERROR, "支付处理中，请勿重复操作");
            }
            transactionTemplate.executeWithoutResult(status -> payInTx(orderNo, userId));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new BusinessException(ErrorCode.SYSTEM_ERROR);
        } finally {
            unlockQuietly(lock, locked);
        }
    }

    /**
     * 支付事务体（在 TransactionTemplate 内执行）
     */
    void payInTx(String orderNo, Long userId) {
        Order order = getByOrderNo(orderNo);
        // 归属校验：支付只能由下单本人发起，防越权替他人支付
        if (!order.getUserId().equals(userId)) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }
        if (order.getStatus() != Order.STATUS_UNPAID) {
            throw new BusinessException(ErrorCode.ORDER_STATUS_ERROR);
        }
        // 服务端兜底的支付截止校验：前端倒计时可被绕过，超时单不允许再支付
        if (LocalDateTime.now().isAfter(order.getPayTimeoutAt())) {
            throw new BusinessException(ErrorCode.ORDER_NO_PAY_TIMEOUT);
        }
        // 拼场：团已结束（成团/失败/取消）则拒绝支付，防止给死团付钱
        if (order.getType() == Order.TYPE_GROUP && order.getGroupId() != null) {
            BookingGroup group = groupService.getByNo(String.valueOf(order.getGroupId()));
            if (group.getStatus() != BookingGroup.STATUS_FORMING) {
                throw new BusinessException(ErrorCode.GROUP_STATUS_ERROR, "该拼场已结束，无法支付");
            }
        }

        // 先落支付流水再改状态：流水是凭证，若改状态失败整体回滚，不会出现"扣了钱没订单状态"
        PaymentRecord record = new PaymentRecord();
        record.setPaymentNo("P" + IdWorker.getIdStr());
        record.setOrderNo(orderNo);
        record.setUserId(userId);
        record.setAmountCents(order.getPayAmountCents());
        record.setType(PaymentRecord.TYPE_PAY);
        record.setStatus(1);
        record.setChannel("MOCK");
        paymentRecordMapper.insert(record);

        LocalDateTime now = LocalDateTime.now();
        int rows = orderMapper.update(null, new LambdaUpdateWrapper<Order>()
                .eq(Order::getOrderNo, orderNo).eq(Order::getStatus, Order.STATUS_UNPAID)
                .set(Order::getStatus, Order.STATUS_PAID)
                .set(Order::getPaidAt, now)
                .set(Order::getUpdatedAt, now));
        if (rows == 0) {
            throw new BusinessException(ErrorCode.ORDER_STATUS_ERROR);
        }

        // 券核销：3已锁定 → 1已使用（订单已确认支付，券正式消耗）
        couponService.useCoupon(order.getCouponId(), orderNo);
        if (order.getType() == Order.TYPE_GROUP) {
            // 成员支付推进成团进度（含发起人首次支付）：内部 CAS 防超员，满员时确认时段并置团已成团
            groupService.onMemberPaid(order);
        } else {
            // 直订：锁定时段 → 已约（按 lock_order_no 定位，幂等）
            JsonUtils.getData(venueClient.confirmSlots(orderNo));
        }

        // 事务提交后再发支付成功消息（避免消费端读到未提交数据）
        runAfterCommit(() -> {
            try {
                rocketMQTemplate.syncSend(MqConstants.TOPIC_ORDER_PAID, new OrderPaidMsg(orderNo, order.getVenueId()));
            } catch (Exception e) {
                log.error("支付事件发送失败（仅影响热度统计）orderNo={}", orderNo, e);
            }
        });
        log.info("订单支付成功 orderNo={} userId={} amount={}", orderNo, userId, order.getPayAmountCents());
    }

    /**
     * 用户取消（仅待支付）。先释放时段（幂等）再本地关单，保证不因远程失败导致时段泄漏。
     */
    public void cancel(String orderNo) {
        Long userId = UserContext.getUserId();
        RLock lock = redissonClient.getLock(String.format(RedisKeyConstants.ORDER_NO_LOCK, orderNo));
        boolean locked = false;
        try {
            locked = lock.tryLock(3, 65, TimeUnit.SECONDS);
            if (!locked) {
                throw new BusinessException(ErrorCode.SYSTEM_ERROR, "操作处理中，请稍后重试");
            }
            transactionTemplate.executeWithoutResult(status -> cancelInTx(orderNo, userId));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new BusinessException(ErrorCode.SYSTEM_ERROR);
        } finally {
            unlockQuietly(lock, locked);
        }
    }

    /**
     * 取消事务体：归属/状态校验 → 释放时段 → CAS 关单 → 退券 → （发起人单）联动取消团。
     */
    void cancelInTx(String orderNo, Long userId) {
        Order order = getByOrderNo(orderNo);
        if (!order.getUserId().equals(userId)) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }
        if (order.getStatus() != Order.STATUS_UNPAID) {
            throw new BusinessException(ErrorCode.ORDER_STATUS_ERROR);
        }
        try {
            // 先释放时段再改本地状态：时段是全局稀缺资源，优先归还；
            // release 按 orderNo 幂等，重复调用安全
            JsonUtils.getData(venueClient.releaseSlots(orderNo));
        } catch (Exception e) {
            log.error("取消订单释放时段异常，待对账任务兜底 orderNo={}", orderNo, e);
        }
        // CAS 关单：与支付/超时关单互斥，非待支付状态此处必然 0 行
        int rows = orderMapper.update(null, new LambdaUpdateWrapper<Order>()
                .eq(Order::getOrderNo, orderNo)
                .eq(Order::getStatus, Order.STATUS_UNPAID)
                .set(Order::getStatus, Order.STATUS_CANCELLED)
                .set(Order::getUpdatedAt, LocalDateTime.now()));
        if (rows == 0) {
            throw new BusinessException(ErrorCode.ORDER_STATUS_ERROR);
        }
        // 券退回（3已锁定→0未使用），couponId 为 null 时方法内部直接返回
        couponService.returnCoupon(order.getCouponId());
        if (Integer.valueOf(Order.TYPE_GROUP).equals(order.getType())) {
            // 发起人取消：内部按 related_order_no 精确匹配团并联动取消，普通成员单无匹配直接返回
            groupService.cancelGroupWhenInitiatorTimeout(orderNo);
        }
        log.info("用户取消订单 orderNo={} userId={}", orderNo, userId);
    }

    /**
     * 超时关单（延迟消息消费与 XXL-Job 兜底共用）。
     */
    public void closeIfUnpaid(String orderNo, String source) {
        RLock lock = redissonClient.getLock(String.format(RedisKeyConstants.ORDER_NO_LOCK, orderNo));
        boolean locked = false;
        try {
            locked = lock.tryLock(3, 65, TimeUnit.SECONDS);
            if (!locked) {
                // 并发处理中，交给下一次触发
                return;
            }
            transactionTemplate.executeWithoutResult(status -> closeInTx(orderNo, source));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new BusinessException(ErrorCode.SYSTEM_ERROR);
        } finally {
            unlockQuietly(lock, locked);
        }
    }

    /**
     * 关单事务体：订单不存在（Seata 回滚后的"幽灵消息"）或已非待支付直接返回（消费幂等）
     */
    void closeInTx(String orderNo, String source) {
        Order order = orderMapper.selectOne(new LambdaQueryWrapper<Order>().eq(Order::getOrderNo, orderNo));
        if (order == null) {
            // Seata 回滚后的"幽灵消息"，直接确认消费
            log.warn("关单消息对应订单不存在，忽略 orderNo={} source={}", orderNo, source);
            return;
        }
        if (order.getStatus() != Order.STATUS_UNPAID) {
            // 已支付/已取消/已退款：无需关单，直接结束（延迟消息与 Job 兜底并发的天然幂等出口）
            return;
        }
        try {
            JsonUtils.getData(venueClient.releaseSlots(orderNo));
        } catch (Exception e) {
            log.error("关单释放时段异常，待对账任务兜底 orderNo={}", orderNo, e);
        }
        int rows = orderMapper.update(null, new LambdaUpdateWrapper<Order>()
                .eq(Order::getOrderNo, orderNo)
                .eq(Order::getStatus, Order.STATUS_UNPAID)
                .set(Order::getStatus, Order.STATUS_CANCELLED)
                .set(Order::getUpdatedAt, LocalDateTime.now()));
        if (rows == 0) {
            return;
        }
        couponService.returnCoupon(order.getCouponId());
        if (Integer.valueOf(Order.TYPE_GROUP).equals(order.getType())) {
            groupService.cancelGroupWhenInitiatorTimeout(orderNo);
        }
        log.info("订单超时关单完成 orderNo={} source={}", orderNo, source);
    }

    /**
     * 生成核销码
     */
    public String generateCheckinCode(String orderNo) {
        Order order = getByOrderNo(orderNo);
        if (!order.getUserId().equals(UserContext.getUserId())) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }
        if (order.getStatus() != Order.STATUS_PAID) {
            throw new BusinessException(ErrorCode.ORDER_STATUS_ERROR, "仅已支付订单可以生成核销码");
        }
        ensureGroupReadyForCheckin(order, "拼场尚未成团，暂不能生成核销码");
        for (int i = 0; i < 3; i++) {
            String code = RandomUtil.randomNumbers(6);
            Boolean ok = redisTemplate.opsForValue().setIfAbsent(String.format(RedisKeyConstants.CHECKIN_CODE, code), orderNo, Duration.ofMinutes(5));
            if (Boolean.TRUE.equals(ok)) {
                // 作废旧码：码可能被截图/泄露，重新生成后旧码必须立即失效
                String oldCode = redisTemplate.opsForValue().get(String.format(RedisKeyConstants.CHECKIN_CODE_OF_ORDER, orderNo));
                if (oldCode != null) {
                    redisTemplate.delete(String.format(RedisKeyConstants.CHECKIN_CODE, oldCode));
                }
                redisTemplate.opsForValue().set(String.format(RedisKeyConstants.CHECKIN_CODE_OF_ORDER, orderNo), code, Duration.ofMinutes(5));
                log.info("核销码生成 orderNo={} userId={}", orderNo, order.getUserId());
                return code;
            }
        }
        // 100 万码空间连续撞 3 次概率可忽略，走到这里视为系统异常
        throw new BusinessException(ErrorCode.SYSTEM_ERROR, "核销码生成繁忙，请重试");
    }

    /**
     * 管理端核销入口：编程式事务
     */
    public OrderVO verify(String code) {
        return transactionTemplate.execute(status -> verifyInTx(code));
    }

    /**
     * 核销事务体：按核销码反查订单 → 校验已成团 → CAS 2已支付→3已完成 → 远程加信用分 → 提交后删码。
     */
    OrderVO verifyInTx(String code) {
        String orderNo = redisTemplate.opsForValue().get(String.format(RedisKeyConstants.CHECKIN_CODE, code));
        if (orderNo == null) {
            throw new BusinessException(ErrorCode.PARAM_ERROR, "核销码无效或已过期");
        }
        Order order = getByOrderNo(orderNo);
        if (order.getStatus() != Order.STATUS_PAID) {
            throw new BusinessException(ErrorCode.ORDER_STATUS_ERROR, "订单状态不支持核销");
        }
        ensureGroupReadyForCheckin(order, "拼场尚未成团，无法核销");
        LocalDateTime now = LocalDateTime.now();
        int rows = orderMapper.update(null, new LambdaUpdateWrapper<Order>()
                .eq(Order::getOrderNo, orderNo)
                .eq(Order::getStatus, Order.STATUS_PAID)
                .set(Order::getStatus, Order.STATUS_COMPLETED)
                .set(Order::getCompletedAt, now)
                .set(Order::getUpdatedAt, now));
        if (rows == 0) {
            throw new BusinessException(ErrorCode.ORDER_STATUS_ERROR, "订单状态不支持核销");
        }
        AdjustCreditDTO adjust = new AdjustCreditDTO();
        adjust.setUserId(order.getUserId());
        adjust.setDelta(1);
        adjust.setReason("到场核销");
        JsonUtils.getData(userClient.adjustCredit(adjust));
        // 事务提交后再删核销码及反向索引，避免远程加分失败回滚后误吞核销码
        runAfterCommit(() -> {
            try {
                redisTemplate.delete(List.of(
                        String.format(RedisKeyConstants.CHECKIN_CODE, code),
                        String.format(RedisKeyConstants.CHECKIN_CODE_OF_ORDER, orderNo)));
            } catch (Exception e) {
                log.warn("清理核销码缓存失败 orderNo={}", orderNo, e);
            }
        });
        order.setStatus(Order.STATUS_COMPLETED);
        order.setCompletedAt(now);
        log.info("订单核销完成 orderNo={} userId={}", orderNo, order.getUserId());
        return toVO(order, true);
    }

    /**
     * 我的订单分页（按订单 ID 倒序≈时间倒序），列表不查明细降低开销
     */
    public PageResult<OrderVO> myOrders(Long userId, long current, long size) {
        long safeCurrent = Math.max(current, 1);
        long safeSize = Math.min(Math.max(size, 1), 100);
        Page<Order> page = orderMapper.selectPage(new Page<>(safeCurrent, safeSize),
                new LambdaQueryWrapper<Order>()
                        .eq(Order::getUserId, userId)
                        .orderByDesc(Order::getId));
        List<OrderVO> list = page.getRecords().stream().map(o -> toVO(o, false)).toList();
        return PageResult.of(list, page.getTotal(), page.getCurrent(), page.getSize());
    }

    /**
     * 管理端订单分页，可按状态过滤（status 为 null 时查全部）
     */
    public PageResult<OrderVO> adminPage(long current, long size, Integer status) {
        long safeCurrent = Math.max(current, 1);
        long safeSize = Math.min(Math.max(size, 1), 100);
        Page<Order> page = orderMapper.selectPage(new Page<>(safeCurrent, safeSize),
                new LambdaQueryWrapper<Order>()
                        .eq(status != null, Order::getStatus, status)
                        .orderByDesc(Order::getId));
        List<OrderVO> list = page.getRecords().stream().map(o -> toVO(o, false)).toList();
        return PageResult.of(list, page.getTotal(), page.getCurrent(), page.getSize());
    }

    /**
     * 订单详情：本人或管理员可见，带时段明细
     */
    public OrderVO detail(String orderNo) {
        Order order = getByOrderNo(orderNo);
        if (!order.getUserId().equals(UserContext.getUserId()) && !UserContext.isAdmin()) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }
        return toVO(order, true);
    }

    /**
     * 评价资格粗校验：该用户在该场馆是否存在已完成订单（venue 评价入口展示用）
     */
    public boolean completedExists(Long userId, Long venueId) {
        Long count = orderMapper.selectCount(new LambdaQueryWrapper<Order>()
                .eq(Order::getUserId, userId)
                .eq(Order::getVenueId, venueId)
                .eq(Order::getStatus, Order.STATUS_COMPLETED));
        return count != null && count > 0;
    }

    /**
     * 评价资格精校验：订单存在、归属该用户、已核销完成、属于该场馆（防冒用他人订单号评价）
     */
    public boolean reviewAllowed(Long userId, Long venueId, String orderNo) {
        Order order = orderMapper.selectOne(new LambdaQueryWrapper<Order>()
                .eq(Order::getOrderNo, orderNo));
        return order != null
                && order.getUserId().equals(userId)
                && order.getVenueId().equals(venueId)
                && order.getStatus() == Order.STATUS_COMPLETED;
    }

    /**
     * 加入拼场：校验 + 创建成员待支付订单（时段不重复锁位）+ 延迟关单消息。
     */
    public OrderCreateVO joinGroup(String groupNo, JoinGroupDTO dto) {
        Long userId = UserContext.getUserId();
        // 幂等键：与直订共用同一 key 规划（idempotent:order:{requestId}），防连点重复下单
        String idempotentKey = String.format(RedisKeyConstants.ORDER_IDEMPOTENT, dto.getRequestId());
        Boolean first = redisTemplate.opsForValue().setIfAbsent(idempotentKey, "1", Duration.ofMinutes(10));
        if (!Boolean.TRUE.equals(first)) {
            throw new BusinessException(ErrorCode.ORDER_DUPLICATE);
        }
        // 用户互斥锁：与直订同一把 order:lock:{userId}，串行化同一用户的下单/加入行为
        RLock userLock = redissonClient.getLock(String.format(RedisKeyConstants.ORDER_USER_LOCK, userId));
        boolean locked = false;
        try {
            locked = userLock.tryLock(3, 65, TimeUnit.SECONDS);
            if (!locked) {
                throw new BusinessException(ErrorCode.ORDER_DUPLICATE);
            }
            return joinGroupInLock(groupNo, dto, userId);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new BusinessException(ErrorCode.SYSTEM_ERROR);
        } finally {
            unlockQuietly(userLock, locked);
        }
    }

    /**
     * joinGroup 锁内主流程：前置快速校验 → 建成员单 → 发延迟关单消息
     */
    private OrderCreateVO joinGroupInLock(String groupNo, JoinGroupDTO dto, Long userId) {
        BookingGroup group = groupService.getByNo(groupNo);
        if (group.getStatus() != BookingGroup.STATUS_FORMING) {
            throw new BusinessException(ErrorCode.GROUP_STATUS_ERROR);
        }
        if (group.getInitiatorId().equals(userId)) {
            throw new BusinessException(ErrorCode.GROUP_JOIN_SELF);
        }
        if (group.getExpireAt().isBefore(LocalDateTime.now())) {
            throw new BusinessException(ErrorCode.GROUP_EXPIRED);
        }
        if (group.getJoinedNum() >= group.getNeedNum()) {
            throw new BusinessException(ErrorCode.GROUP_FULL);
        }
        if (groupService.isMember(group.getId(), userId)) {
            throw new BusinessException(ErrorCode.GROUP_STATUS_ERROR, "您已加入该拼场");
        }
        // 成员订单不锁时段：时段已被团主订单整包锁定，成员支付成功即共享同一批时段
        Order order = groupService.createMemberOrder(group, userId, dto.getCouponId());
        try {
            rocketMQTemplate.syncSendDelayTimeMills(MqConstants.TOPIC_ORDER_DELAY_CLOSE,
                    new OrderDelayCloseMsg(order.getOrderNo()), payTimeoutMinutes * 60_000L);
        } catch (Exception e) {
            log.error("拼场成员延迟关单消息发送失败（orderTimeoutJob 将兜底）orderNo={}", order.getOrderNo(), e);
        }
        OrderCreateVO vo = new OrderCreateVO();
        vo.setOrderNo(order.getOrderNo());
        vo.setPayAmountCents(order.getPayAmountCents());
        vo.setPayTimeoutMs(payTimeoutMinutes * 60_000L);
        return vo;
    }

    private void ensureGroupReadyForCheckin(Order order, String errorMsg) {
        if (Integer.valueOf(Order.TYPE_GROUP).equals(order.getType()) && order.getGroupId() != null) {
            BookingGroup group = groupService.getByNo(String.valueOf(order.getGroupId()));
            if (!Integer.valueOf(BookingGroup.STATUS_SUCCESS).equals(group.getStatus())) {
                throw new BusinessException(ErrorCode.GROUP_STATUS_ERROR, errorMsg);
            }
        }
    }

    private void unlockQuietly(RLock lock, boolean locked) {
        if (locked && lock != null && lock.isHeldByCurrentThread()) {
            try {
                lock.unlock();
            } catch (Exception e) {
                log.warn("释放订单分布式锁失败", e);
            }
        }
    }

    private void runAfterCommit(Runnable action) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    action.run();
                }
            });
        } else {
            action.run();
        }
    }

    /**
     * Sentinel 限流兜底：QPS 超限直接返回 429 语义
     */
    public OrderCreateVO createOrderBlockHandler(CreateOrderDTO dto, BlockException e) {
        log.warn("下单接口触发限流 requestId={}", dto.getRequestId());
        throw new BusinessException(ErrorCode.TOO_MANY_REQUESTS);
    }

    /**
     * 按订单号查询订单，不存在抛 ORDER_NOT_FOUND（内部兜底了"查无此单"的空指针防御）
     */
    private Order getByOrderNo(String orderNo) {
        Order order = orderMapper.selectOne(new LambdaQueryWrapper<Order>()
                .eq(Order::getOrderNo, orderNo));
        if (order == null) {
            throw new BusinessException(ErrorCode.ORDER_NOT_FOUND);
        }
        return order;
    }

    /**
     * Order → OrderVO 转换：雪花 ID 由 common 的 JacksonConfig 序列化为字符串防前端精度丢失
     */
    public OrderVO toVO(Order order, boolean withItems) {
        OrderVO vo = new OrderVO();
        vo.setOrderNo(order.getOrderNo());
        vo.setUserId(order.getUserId());
        vo.setVenueId(order.getVenueId());
        vo.setVenueName(order.getVenueName());
        vo.setType(order.getType());
        // 对外团号 = 团表雪花 ID 的字符串形式
        vo.setGroupNo(order.getGroupId() == null ? null : String.valueOf(order.getGroupId()));
        vo.setStatus(order.getStatus());
        vo.setTotalAmountCents(order.getTotalAmountCents());
        vo.setDiscountAmountCents(order.getDiscountAmountCents());
        vo.setPayAmountCents(order.getPayAmountCents());
        vo.setSlotCount(order.getSlotCount());
        vo.setSlotDate(order.getSlotDate());
        vo.setStartTime(order.getStartTime());
        vo.setEndTime(order.getEndTime());
        vo.setPayTimeoutAt(order.getPayTimeoutAt());
        vo.setPaidAt(order.getPaidAt());
        vo.setCompletedAt(order.getCompletedAt());
        vo.setCreatedAt(order.getCreatedAt());
        if (withItems) {
            List<OrderItem> items = orderItemMapper.selectList(new LambdaQueryWrapper<OrderItem>()
                    .eq(OrderItem::getOrderNo, order.getOrderNo())
                    .orderByAsc(OrderItem::getStartTime));
            vo.setItems(items.stream().map(i -> {
                OrderItemVO iv = new OrderItemVO();
                iv.setSlotId(i.getSlotId());
                iv.setCourtId(i.getCourtId());
                iv.setCourtName(i.getCourtName());
                iv.setSlotDate(i.getSlotDate());
                iv.setStartTime(i.getStartTime());
                iv.setEndTime(i.getEndTime());
                iv.setPriceCents(i.getPriceCents());
                return iv;
            }).toList());
        }
        return vo;
    }
}









