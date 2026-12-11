package com.fitvenue.order.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fitvenue.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 支付/退款流水（模拟第三方支付，留痕用于对账）
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("t_payment_record")
public class PaymentRecord extends BaseEntity {

    /**
     * 流水类型：支付
     */
    public static final int TYPE_PAY = 1;
    /**
     * 流水类型：退款
     */
    public static final int TYPE_REFUND = 2;

    /**
     * 自增主键
     */
    @TableId(type = IdType.AUTO)
    private Long id;

    /**
     * 流水号：支付 "P"+雪花ID / 退款 "R"+雪花ID，唯一（对账按单号聚合后按流水号定位）
     */
    private String paymentNo;

    /**
     * 关联订单号
     */
    private String orderNo;

    /**
     * 付款/收款用户 ID
     */
    private Long userId;

    /**
     * 交易金额（分）：支付=订单实付额，退款=全额退实付额
     */
    private Long amountCents;

    /**
     * 1支付 2退款
     */
    private Integer type;

    /**
     * 1成功（模拟渠道只有成功态；失败单不会产生流水）
     */
    private Integer status;

    /**
     * 支付渠道：MOCK 模拟
     */
    private String channel;
}