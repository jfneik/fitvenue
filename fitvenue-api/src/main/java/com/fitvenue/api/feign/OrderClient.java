package com.fitvenue.api.feign;

import com.fitvenue.common.result.Result;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * 订单服务 Feign 客户端（venue-service 评价资格校验用，接口前缀 /inner/order/**）。
 * 评价前必须确认用户真实完成过订单，防止刷评；两层校验接口对应粗/精两种场景，
 * 约定所有方法返回 Result 外壳，调用方用 JsonUtils.getData 解包，降级由 fallbackFactory fail-fast。
 */
@FeignClient(name = "fitvenue-order", contextId = "orderClient", fallbackFactory = OrderClientFallbackFactory.class)
public interface OrderClient {

    /**
     * 该用户在该场馆是否有已完成订单（粗校验）：
     * 用于"能不能评价"的宽松判断场景（如评价入口的展示控制）
     */
    @GetMapping("/inner/order/completed-exists")
    Result<Boolean> completedExists(@RequestParam("userId") Long userId, @RequestParam("venueId") Long venueId);

    /**
     * 评价资格精校验：订单存在 + 归属该用户 + 已核销完成 + 属于该场馆。
     * 提交评价时调用，一条订单只能评一次由唯一键 uk_order_no 兜底
     */
    @GetMapping("/inner/order/review-allowed")
    Result<Boolean> reviewAllowed(@RequestParam("userId") Long userId,
                                  @RequestParam("venueId") Long venueId,
                                  @RequestParam("orderNo") String orderNo);
}