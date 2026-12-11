package com.fitvenue.order.controller;

import com.fitvenue.common.result.Result;
import com.fitvenue.order.service.OrderService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 内部接口：仅供其他服务通过 Feign 调用（X-Inner-Token 保护）
 */
@RestController
@RequestMapping("/inner/order")
@RequiredArgsConstructor
public class InnerOrderController {

    private final OrderService orderService;

    /**
     * 评价资格粗校验：该用户在该场馆是否有已完成订单（venue 评价入口展示控制）
     */
    @GetMapping("/completed-exists")
    public Result<Boolean> completedExists(@RequestParam("userId") Long userId,
                                           @RequestParam("venueId") Long venueId) {
        return Result.ok(orderService.completedExists(userId, venueId));
    }

    /**
     * 评价资格精校验：订单存在+归属该用户+已核销+属于该场馆（提交评价时校验，防冒用订单号）
     */
    @GetMapping("/review-allowed")
    public Result<Boolean> reviewAllowed(@RequestParam("userId") Long userId,
                                         @RequestParam("venueId") Long venueId,
                                         @RequestParam("orderNo") String orderNo) {
        return Result.ok(orderService.reviewAllowed(userId, venueId, orderNo));
    }
}