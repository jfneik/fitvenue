package com.fitvenue.venue.listener;

import com.fitvenue.common.constant.MqConstants;
import com.fitvenue.common.constant.RedisKeyConstants;
import com.fitvenue.common.msg.OrderPaidMsg;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.rocketmq.spring.annotation.RocketMQMessageListener;
import org.apache.rocketmq.spring.core.RocketMQListener;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * 订单支付成功消费者：维护场馆周热度榜（venue:hot:week，score=支付次数）。
 * 幂等：Redis SETNX mq:consumed:T_ORDER_PAID:{orderNo}（TTL 24h）去重——同一订单的重复消息
 * （生产者重发/消费者重试）不重复加分，未抢到即视为已消费，直接 return ACK。
 */
@Slf4j
@Component
@RequiredArgsConstructor
@RocketMQMessageListener(topic = MqConstants.TOPIC_ORDER_PAID, consumerGroup = "fitvenue-venue-paid-group")
public class OrderPaidListener implements RocketMQListener<OrderPaidMsg> {

    private final StringRedisTemplate stringRedisTemplate;

    /**
     * 消费支付成功消息：SETNX 去重 → ZINCRBY 热度 +1 → 续 8 天 TTL（滑动窗口）。
     * 整体 try/catch 后正常返回（ACK）：热度是旁路统计，失败不重试、不阻塞队列、不影响交易主链路
     */
    @Override
    public void onMessage(OrderPaidMsg message) {
        if (message == null || message.getVenueId() == null
                || message.getOrderNo() == null || message.getOrderNo().isBlank()) {
            return;
        }
        try {
            // 消费去重：SETNX 成功说明首次消费
            String dedupKey = String.format(RedisKeyConstants.MQ_CONSUMED, MqConstants.TOPIC_ORDER_PAID, message.getOrderNo());
            Boolean first = stringRedisTemplate.opsForValue().setIfAbsent(dedupKey, "1", Duration.ofHours(24));
            if (!Boolean.TRUE.equals(first)) {
                // 已消费过：直接丢弃（幂等）
                return;
            }
            // 热度 +1
            stringRedisTemplate.opsForZSet().incrementScore(
                    RedisKeyConstants.VENUE_HOT_WEEK, String.valueOf(message.getVenueId()), 1);
            // 滑动 8 天窗口（周榜 > 7 天余量）
            stringRedisTemplate.expire(RedisKeyConstants.VENUE_HOT_WEEK, Duration.ofDays(8));
            log.info("场馆热度更新 venueId={}, orderNo={}", message.getVenueId(), message.getOrderNo());
        } catch (Exception e) {
            // 热度统计为旁路逻辑，失败不重试不阻塞队列，仅告警
            log.error("处理支付成功消息失败 msg={}", message, e);
        }
    }
}