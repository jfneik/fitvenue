package com.fitvenue.venue.listener;

import com.fitvenue.common.constant.MqConstants;
import com.fitvenue.common.msg.CalendarEvictMsg;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.rocketmq.spring.annotation.RocketMQMessageListener;
import org.apache.rocketmq.spring.core.RocketMQListener;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/**
 * 时段日历缓存失效消费者：延迟双删的"第二删"——锁位/确认/释放后立即删一次日历缓存，
 * 1s 后本消费者再删一次，清除并发读在"删后写前"回填的旧缓存。
 */
@Slf4j
@Component
@RequiredArgsConstructor
@RocketMQMessageListener(topic = MqConstants.TOPIC_CALENDAR_EVICT, consumerGroup = "fitvenue-venue-calendar-group")
public class CalendarEvictListener implements RocketMQListener<CalendarEvictMsg> {

    private final StringRedisTemplate stringRedisTemplate;

    /**
     * 消费延迟双删消息：删除消息体携带的 (courtId, date) 日历缓存键集合。
     * 异常吞掉并正常 ACK：第一删已完成，第二删丢失只影响秒级旧缓存，重试反而无意义
     */
    @Override
    public void onMessage(CalendarEvictMsg message) {
        if (message == null || message.getCalendarKeys() == null || message.getCalendarKeys().isEmpty()) {
            return;
        }
        try {
            stringRedisTemplate.delete(message.getCalendarKeys());
            log.info("延迟双删日历缓存完成 keys={}", message.getCalendarKeys());
        } catch (Exception e) {
            log.error("延迟双删日历缓存失败 keys={}", message.getCalendarKeys(), e);
        }
    }
}