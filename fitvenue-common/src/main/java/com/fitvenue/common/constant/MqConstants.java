package com.fitvenue.common.constant;

/**
 * MQ 主题与消息体规划（全项目唯一出处）
 */
public final class MqConstants {

    private MqConstants() {
    }

    /** 订单延迟关单消息（生产：order-service，消费：order-service） */
    public static final String TOPIC_ORDER_DELAY_CLOSE = "T_ORDER_DELAY_CLOSE";
    /** 订单支付成功（生产：order-service，消费：venue-service 更新热度） */
    public static final String TOPIC_ORDER_PAID = "T_ORDER_PAID";
    /** 领券秒杀削峰（生产：order-service，消费：order-service） */
    public static final String TOPIC_COUPON_CLAIMED = "T_COUPON_CLAIMED";
    /** 时段日历缓存延迟双删（生产：venue-service，消费：venue-service） */
    public static final String TOPIC_CALENDAR_EVICT = "T_CALENDAR_EVICT";
    /** 拼场团到期处理消息（生产：order-service 创建团时延迟发送，消费：order-service） */
    public static final String TOPIC_GROUP_DELAY_CLOSE = "T_GROUP_DELAY_CLOSE";
}