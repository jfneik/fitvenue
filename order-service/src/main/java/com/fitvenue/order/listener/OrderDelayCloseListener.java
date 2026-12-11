package com.fitvenue.order.listener;

import com.fitvenue.common.constant.MqConstants;
import com.fitvenue.common.msg.OrderDelayCloseMsg;
import com.fitvenue.order.service.OrderService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.rocketmq.spring.annotation.RocketMQMessageListener;
import org.apache.rocketmq.spring.core.RocketMQListener;
import org.springframework.stereotype.Component;

/**
 * 订单延迟关单消费者：payTimeout 到点后检查订单，未支付则关单+释放时段+退券
 */
@Slf4j
@Component
@RequiredArgsConstructor
@RocketMQMessageListener(topic = MqConstants.TOPIC_ORDER_DELAY_CLOSE, consumerGroup = "fitvenue-order-delay-close-group")
public class OrderDelayCloseListener implements RocketMQListener<OrderDelayCloseMsg> {

    private final OrderService orderService;

    /**
     * 消息入口：仅记日志与委托，业务全部收敛在 OrderService.closeIfUnpaid
     */
    @Override
    public void onMessage(OrderDelayCloseMsg msg) {
        if (msg == null || msg.getOrderNo() == null || msg.getOrderNo().isBlank()) {
            log.warn("忽略空延迟关单消息");
            return;
        }
        log.info("收到延迟关单消息 orderNo={}", msg.getOrderNo());
        orderService.closeIfUnpaid(msg.getOrderNo(), "mq-delay");
    }
}
