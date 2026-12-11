package com.fitvenue.common.msg;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/**
 * 订单支付成功消息：order-service 支付成功后发布，venue-service 消费，
 * 给场馆热度 ZSet（venue:hot:week）做 ZINCRBY；消费端用 Redis SETNX 去重防重复加分。
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class OrderPaidMsg implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 订单号，日志排查与消费去重依据 */
    private String orderNo;
    /** 场馆 ID，热度加分的 member 维度 */
    private Long venueId;
}