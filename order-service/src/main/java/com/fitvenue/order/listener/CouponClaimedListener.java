package com.fitvenue.order.listener;

import com.fitvenue.common.constant.MqConstants;
import com.fitvenue.common.msg.CouponClaimedMsg;
import com.fitvenue.order.service.CouponService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.rocketmq.spring.annotation.RocketMQMessageListener;
import org.apache.rocketmq.spring.core.RocketMQListener;
import org.springframework.stereotype.Component;

/**
 * 领券消息消费者：Lua 预扣成功后异步落库
 */
@Slf4j
@Component
@RequiredArgsConstructor
@RocketMQMessageListener(topic = MqConstants.TOPIC_COUPON_CLAIMED, consumerGroup = "fitvenue-order-coupon-claimed-group")
public class CouponClaimedListener implements RocketMQListener<CouponClaimedMsg> {

    private final CouponService couponService;

    /**
     * 消息入口：落库 + 扣 DB 库存；onClaimed 内部抛出的异常交给 MQ 重试
     */
    @Override
    public void onMessage(CouponClaimedMsg msg) {
        if (msg == null || msg.getTemplateId() == null || msg.getUserId() == null) {
            log.warn("忽略空领券消息");
            return;
        }
        log.info("收到领券消息 templateId={} userId={}", msg.getTemplateId(), msg.getUserId());
        couponService.onClaimed(msg.getTemplateId(), msg.getUserId());
    }
}
