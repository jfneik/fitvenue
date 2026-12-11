package com.fitvenue.order.controller;

import com.fitvenue.common.context.UserContext;
import com.fitvenue.common.result.Result;
import com.fitvenue.order.service.CouponService;
import com.fitvenue.order.vo.CouponTemplateVO;
import com.fitvenue.order.vo.UserCouponVO;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 优惠券接口：领券中心 / 领券秒杀 / 我的卡券 / 可用券推荐
 */
@RestController
@RequestMapping("/api/coupon")
@RequiredArgsConstructor
public class CouponController {

    private final CouponService couponService;

    /**
     * 领券中心：上线中且未结束的券模板列表（剩余库存为 Redis 预扣口径）
     */
    @GetMapping("/templates")
    public Result<List<CouponTemplateVO>> templates() {
        return Result.ok(couponService.listTemplates());
    }

    /**
     * 领券秒杀：Lua 原子去重+扣减，MQ 异步落库；成功仅代表"受理"，稍后在我的卡券可见
     */
    @PostMapping("/{templateId}/claim")
    public Result<Void> claim(@PathVariable Long templateId) {
        couponService.claim(templateId, UserContext.getUserId());
        return Result.ok();
    }

    /**
     * 我的优惠券：全部状态（未使用/已使用/已过期/已锁定），附模板信息
     */
    @GetMapping("/mine")
    public Result<List<UserCouponVO>> mine() {
        return Result.ok(couponService.mine(UserContext.getUserId()));
    }

    /**
     * 下单可用券：传入订单金额（分），返回可达门槛且未过期的券，按优惠额降序并标记最优推荐
     */
    @GetMapping("/usable")
    public Result<List<UserCouponVO>> usable(@RequestParam("totalCents") long totalCents) {
        return Result.ok(couponService.usable(UserContext.getUserId(), totalCents));
    }
}