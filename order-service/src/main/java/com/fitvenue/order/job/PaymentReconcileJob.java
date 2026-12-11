package com.fitvenue.order.job;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fitvenue.order.entity.Order;
import com.fitvenue.order.entity.PaymentRecord;
import com.fitvenue.order.mapper.OrderMapper;
import com.fitvenue.order.mapper.PaymentRecordMapper;
import com.xxl.job.core.context.XxlJobHelper;
import com.xxl.job.core.handler.annotation.XxlJob;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 支付对账任务：已支付订单必须存在成功支付流水且金额一致；已退款订单必须存在退款流水
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class PaymentReconcileJob {

    private final OrderMapper orderMapper;
    private final PaymentRecordMapper paymentRecordMapper;

    /**
     * 每日 2 点执行：批量拉取已支付/已完成/已退款订单 + 关联流水
     */
    @XxlJob("paymentReconcileJob")
    public void paymentReconcileJob() {
        // id 游标分页：全量遍历，避免"limit 1000"导致存量超限后尾部订单永不核对
        long cursor = 0L;
        int totalChecked = 0, mismatch = 0;
        while (true) {
            List<Order> paidOrders = orderMapper.selectList(new LambdaQueryWrapper<Order>()
                    .in(Order::getStatus, Order.STATUS_PAID, Order.STATUS_COMPLETED, Order.STATUS_REFUNDED)
                    .gt(Order::getId, cursor)
                    .orderByAsc(Order::getId)
                    .last("limit 500"));
            if (paidOrders.isEmpty()) {
                break;
            }
            cursor = paidOrders.get(paidOrders.size() - 1).getId();
            totalChecked += paidOrders.size();
            List<PaymentRecord> records = paymentRecordMapper.selectList(new LambdaQueryWrapper<PaymentRecord>()
                    .in(PaymentRecord::getOrderNo, paidOrders.stream().map(Order::getOrderNo).toList()));
            // 按订单号分组，后续逐单 O(1) 取流水
            Map<String, List<PaymentRecord>> byOrder = records.stream().collect(Collectors.groupingBy(PaymentRecord::getOrderNo));
            for (Order order : paidOrders) {
                List<PaymentRecord> list = byOrder.get(order.getOrderNo());
                // 核对点 1：已支付订单必须有成功支付流水
                boolean hasPay = list != null && list.stream().anyMatch(r -> r.getType() == PaymentRecord.TYPE_PAY && r.getStatus() == 1);
                if (!hasPay) {
                    log.error("[对账异常] 订单已支付但缺少成功支付流水 orderNo={}", order.getOrderNo());
                    mismatch++;
                    continue;
                }
                // 核对点 2：支付流水合计 == 订单实付金额
                Long paidSum = list.stream().filter(r -> r.getType() == PaymentRecord.TYPE_PAY && r.getStatus() == 1)
                        .mapToLong(PaymentRecord::getAmountCents).sum();
                if (!order.getPayAmountCents().equals(paidSum)) {
                    log.error("[对账异常] 支付金额不一致 orderNo={} 订单={} 流水={}",
                            order.getOrderNo(), order.getPayAmountCents(), paidSum);
                    mismatch++;
                }
                // 核对点 3+4：已退款订单必须有退款流水，且退款合计==实付、退款恰好一笔
                if (order.getStatus() == Order.STATUS_REFUNDED) {
                    Long refundSum = list.stream()
                            .filter(r -> r.getType() == PaymentRecord.TYPE_REFUND && r.getStatus() == 1)
                            .mapToLong(PaymentRecord::getAmountCents).sum();
                    long refundCnt = list.stream().filter(r -> r.getType() == PaymentRecord.TYPE_REFUND && r.getStatus() == 1).count();
                    if (refundCnt != 1 || !order.getPayAmountCents().equals(refundSum)) {
                        log.error("[对账异常] 退款流水异常（笔数={} 合计={} 应为={}）orderNo={}",
                                refundCnt, refundSum, order.getPayAmountCents(), order.getOrderNo());
                        mismatch++;
                    }
                }
            }
        }
        String msg = "对账订单=" + totalChecked + "，异常=" + mismatch;
        log.info("paymentReconcileJob 执行完成: {}", msg);
        // 有异常时任务置为失败：XXL-Job 控制台可见红色告警，可配置告警邮件通知值班人员
        if (mismatch > 0) {
            XxlJobHelper.handleFail(msg);
        } else {
            XxlJobHelper.handleSuccess(msg);
        }
    }
}
