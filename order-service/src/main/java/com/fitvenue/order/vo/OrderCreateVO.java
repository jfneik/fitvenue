package com.fitvenue.order.vo;

import lombok.Data;

import java.io.Serializable;

/**
 * 下单响应
 */
@Data
public class OrderCreateVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 新订单号（后续支付/取消/查详情都用它）
     */
    private String orderNo;
    /**
     * 应付金额（分），拼场成员单为本人 AA 份额减券
     */
    private Long payAmountCents;
    /**
     * 支付剩余毫秒数（超时自动关单）
     */
    private Long payTimeoutMs;
}