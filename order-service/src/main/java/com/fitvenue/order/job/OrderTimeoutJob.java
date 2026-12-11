package com.fitvenue.order.job;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.fitvenue.order.entity.BookingGroup;
import com.fitvenue.order.entity.Order;
import com.fitvenue.order.mapper.BookingGroupMapper;
import com.fitvenue.order.mapper.OrderMapper;
import com.fitvenue.order.service.OrderService;
import com.xxl.job.core.context.XxlJobHelper;
import com.xxl.job.core.handler.annotation.XxlJob;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 订单超时兜底任务
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OrderTimeoutJob {

    private final OrderMapper orderMapper;
    private final BookingGroupMapper groupMapper;
    private final OrderService orderService;

    /**
     * 分批 limit 200：避免积压大时单次拉取过多拖垮任务线程，一轮处理不完下一轮继续
     */
    @XxlJob("orderTimeoutJob")
    public void orderTimeoutJob() {
        // 1. 超时关单：扫描待支付且已过 pay_timeout_at 的订单，复用与 MQ 消费者完全相同的关单逻辑
        List<Order> timeoutOrders = orderMapper.selectList(new LambdaQueryWrapper<Order>()
                .eq(Order::getStatus, Order.STATUS_UNPAID)
                .lt(Order::getPayTimeoutAt, LocalDateTime.now())
                .orderByAsc(Order::getId)
                .last("limit 200"));
        for (Order order : timeoutOrders) {
            try {
                orderService.closeIfUnpaid(order.getOrderNo(), "xxl-job");
            } catch (Exception e) {
                log.error("兜底关单失败 orderNo={}", order.getOrderNo(), e);
            }
        }

        // 2. 超时自动完成（避免订单永远停留在已支付；拼场单必须已成团才允许自动完成，避免吞掉未成团退款）
        List<Order> stalePaid = orderMapper.selectList(new LambdaQueryWrapper<Order>()
                .eq(Order::getStatus, Order.STATUS_PAID)
                .le(Order::getSlotDate, LocalDate.now())
                .orderByAsc(Order::getSlotDate)
                .orderByAsc(Order::getId)
                .last("limit 200"));
        int completed = 0;
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime deadline = now.minusHours(6);
        for (Order order : stalePaid) {
            if (order.getSlotDate() == null || order.getEndTime() == null) {
                continue;
            }
            if (order.getSlotDate().atTime(order.getEndTime()).isAfter(deadline)) {
                continue;
            }
            if (Integer.valueOf(Order.TYPE_GROUP).equals(order.getType())) {
                if (order.getGroupId() == null) {
                    continue;
                }
                BookingGroup group = groupMapper.selectById(order.getGroupId());
                if (group == null || !Integer.valueOf(BookingGroup.STATUS_SUCCESS).equals(group.getStatus())) {
                    continue;
                }
            }
            // CAS 2→3：与场馆管理员核销并发时只有一方成功，自动完成不计信用分（用户未到场）
            int rows = orderMapper.update(null, new LambdaUpdateWrapper<Order>()
                    .eq(Order::getOrderNo, order.getOrderNo())
                    .eq(Order::getStatus, Order.STATUS_PAID)
                    .set(Order::getStatus, Order.STATUS_COMPLETED)
                    .set(Order::getCompletedAt, now)
                    .set(Order::getUpdatedAt, now));
            completed += rows;
        }
        String msg = "超时关单扫描=" + timeoutOrders.size() + "，自动完成=" + completed;
        log.info("orderTimeoutJob 执行完成: {}", msg);
        XxlJobHelper.handleSuccess(msg);
    }
}