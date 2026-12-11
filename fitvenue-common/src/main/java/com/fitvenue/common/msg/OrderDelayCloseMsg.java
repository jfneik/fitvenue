package com.fitvenue.common.msg;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/**
 * 订单延迟关单消息：下单事务提交后发送（afterCommit），延迟时长=支付超时时间（默认 15 分钟）。
 * 到点检查订单仍"待支付"则关单+释放时段+退券；已支付/已取消则直接 ACK（状态机幂等）。
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class OrderDelayCloseMsg implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 订单号（= t_order.id 的字符串形式），消费者加 Redisson 订单锁后做状态 CAS */
    private String orderNo;
}