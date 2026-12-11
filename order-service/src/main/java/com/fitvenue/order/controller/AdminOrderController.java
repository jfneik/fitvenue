package com.fitvenue.order.controller;

import com.fitvenue.common.annotation.RequireRole;
import com.fitvenue.common.result.PageResult;
import com.fitvenue.common.result.Result;
import com.fitvenue.order.dto.VerifyCodeDTO;
import com.fitvenue.order.service.OrderService;
import com.fitvenue.order.vo.OrderVO;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 管理端订单接口：全部订单分页 / 核销（需 ADMIN）
 */
@RestController
@RequestMapping("/api/admin/order")
@RequiredArgsConstructor
@RequireRole("ADMIN")
public class AdminOrderController {

    private final OrderService orderService;

    /**
     * 全部订单分页（可按状态过滤），管理端运营/客服查单入口
     */
    @GetMapping("/page")
    public Result<PageResult<OrderVO>> page(
            @RequestParam(value = "current", defaultValue = "1") long current,
            @RequestParam(value = "size", defaultValue = "10") long size,
            @RequestParam(value = "status", required = false) Integer status) {
        return Result.ok(orderService.adminPage(current, size, status));
    }

    /**
     * 核销：凭用户出示的 6 位核销码把订单推进为已完成，并给用户信用分 +1
     */
    @PostMapping("/verify")
    public Result<OrderVO> verify(@Valid @RequestBody VerifyCodeDTO dto) {
        return Result.ok(orderService.verify(dto.getCode()));
    }
}
