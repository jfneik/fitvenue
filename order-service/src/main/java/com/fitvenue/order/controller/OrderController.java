package com.fitvenue.order.controller;

import com.fitvenue.common.context.UserContext;
import com.fitvenue.common.result.PageResult;
import com.fitvenue.common.result.Result;
import com.fitvenue.order.dto.CreateOrderDTO;
import com.fitvenue.order.dto.JoinGroupDTO;
import com.fitvenue.order.service.OrderService;
import com.fitvenue.order.vo.OrderCreateVO;
import com.fitvenue.order.vo.OrderVO;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 订单接口：下单/支付/取消/详情/核销码（登录态，Controller 只做参数接收与鉴权透传，业务在 Service）
 */
@RestController
@RequestMapping("/api/order")
@RequiredArgsConstructor
public class OrderController {

    private final OrderService orderService;

    /**
     * 创建订单（type=1 直订 / type=2 发起拼场）。
     * 幂等键 requestId + Seata 全局事务 + 延迟关单消息都收敛在 OrderService.createOrder
     */
    @PostMapping
    public Result<OrderCreateVO> create(@Valid @RequestBody CreateOrderDTO dto) {
        return Result.ok(orderService.createOrder(dto));
    }

    /**
     * 加入拼场：创建成员待支付订单，返回订单号后由前端走 /pay 支付（时段不重复锁位）
     */
    @PostMapping("/group/{groupNo}/join")
    public Result<OrderCreateVO> joinGroup(@PathVariable String groupNo,
                                           @Valid @RequestBody JoinGroupDTO dto) {
        return Result.ok(orderService.joinGroup(groupNo, dto));
    }

    /**
     * 我的订单分页（当前登录用户，按创建时间倒序）
     */
    @GetMapping("/my")
    public Result<PageResult<OrderVO>> my(@RequestParam(value = "current", defaultValue = "1") long current,
                                          @RequestParam(value = "size", defaultValue = "10") long size) {
        return Result.ok(orderService.myOrders(UserContext.getUserId(), current, size));
    }

    /**
     * 订单详情（含时段明细；拼场单附团信息，仅本人或管理员可见）
     */
    @GetMapping("/{orderNo}")
    public Result<OrderVO> detail(@PathVariable String orderNo) {
        return Result.ok(orderService.detail(orderNo));
    }

    /**
     * 模拟支付：真实场景对接第三方支付回调，此处直接推进订单状态机 1→2
     */
    @PostMapping("/{orderNo}/pay")
    public Result<Void> pay(@PathVariable String orderNo) {
        orderService.pay(orderNo);
        return Result.ok();
    }

    /**
     * 取消订单（仅待支付）：释放时段、退回锁定的优惠券
     */
    @PostMapping("/{orderNo}/cancel")
    public Result<Void> cancel(@PathVariable String orderNo) {
        orderService.cancel(orderNo);
        return Result.ok();
    }

    /**
     * 生成 6 位核销码（仅已支付订单，5 分钟有效、一次性），到场后交管理员核销
     */
    @GetMapping("/{orderNo}/checkin-code")
    public Result<String> checkinCode(@PathVariable String orderNo) {
        return Result.ok(orderService.generateCheckinCode(orderNo));
    }
}
