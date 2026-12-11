package com.fitvenue.order.job;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fitvenue.common.constant.RedisKeyConstants;
import com.fitvenue.order.entity.CouponTemplate;
import com.fitvenue.order.mapper.CouponTemplateMapper;
import com.fitvenue.order.service.CouponService;
import com.xxl.job.core.context.XxlJobHelper;
import com.xxl.job.core.handler.annotation.XxlJob;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 优惠券库存对账任务
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class CouponStockReconcileJob {

    /**
     * 对账原子脚本：读-判-写在 Redis 单线程内完成，消除 Java 端 GET→SET 两步的竞态窗口
     */
    private final DefaultRedisScript<Long> reconcileScript = createReconcileScript();

    /**
     * 从 classpath 加载 Lua 脚本
     */
    private static DefaultRedisScript<Long> createReconcileScript() {
        DefaultRedisScript<Long> script = new DefaultRedisScript<>();
        script.setLocation(new ClassPathResource("lua/coupon_reconcile.lua"));
        script.setResultType(Long.class);
        return script;
    }

    private final CouponTemplateMapper templateMapper;
    private final StringRedisTemplate redisTemplate;
    private final CouponService couponService;

    /**
     * 每 10 分钟执行：先做过期券标记
     */
    @XxlJob("couponStockReconcileJob")
    public void couponStockReconcileJob() {
        // 1. 过期券标记
        couponService.expireStaleCoupons();

        // 2. 库存对账：Lua 原子"仅向下修正"
        List<CouponTemplate> templates = templateMapper.selectList(new LambdaQueryWrapper<>());
        int fixed = 0;
        for (CouponTemplate template : templates) {
            String key = String.format(RedisKeyConstants.COUPON_STOCK, template.getId());
            // 键不存在跳过
            if (!Boolean.TRUE.equals(redisTemplate.hasKey(key))) {
                continue;
            }
            int dbStock = template.getRemainStock() == null ? 0 : template.getRemainStock();
            Long result = redisTemplate.execute(reconcileScript, List.of(key), String.valueOf(dbStock));
            if (result != null && result == 1L) {
                log.warn("[券库存对账] 超发方向漂移已向下修正 templateId={} db={}", template.getId(), dbStock);
                fixed++;
            }
        }
        String msg = "模板数=" + templates.size() + "，向下修正=" + fixed;
        log.info("couponStockReconcileJob 执行完成: {}", msg);
        XxlJobHelper.handleSuccess(msg);
    }
}











