package com.fitvenue.api.feign;

import com.fitvenue.common.exception.BusinessException;
import com.fitvenue.common.result.ErrorCode;
import com.fitvenue.common.result.Result;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.openfeign.FallbackFactory;
import org.springframework.stereotype.Component;

/**
 * 订单服务降级工厂：评价资格校验 fail-fast——查询不到资格就不允许评价，
 * 绝不能降级放行（否则刷评者可在订单服务故障期间绕过校验提交评价）。
 * 用 FallbackFactory 而非 Fallback 类：能拿到 cause 记入日志，保留排查线索。
 */
@Slf4j
@Component
public class OrderClientFallbackFactory implements FallbackFactory<OrderClient> {

    /**
     * 每次降级触发时回调，返回"直接抛异常"的匿名实现；
     * 两个接口语义相同，统一抛 REMOTE_ERROR，提示哪个服务不可用。
     */
    @Override
    public OrderClient create(Throwable cause) {
        log.error("order-service 调用降级: {}", cause == null ? "unknown" : cause.getMessage());
        return new OrderClient() {
            @Override
            public Result<Boolean> completedExists(Long userId, Long venueId) {
                throw new BusinessException(ErrorCode.REMOTE_ERROR, "订单服务暂不可用，请稍后重试");
            }

            @Override
            public Result<Boolean> reviewAllowed(Long userId, Long venueId, String orderNo) {
                throw new BusinessException(ErrorCode.REMOTE_ERROR, "订单服务暂不可用，请稍后重试");
            }
        };
    }
}