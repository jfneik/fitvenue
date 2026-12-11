package com.fitvenue.order.vo;

import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 优惠券模板 VO（领券中心）
 */
@Data
public class CouponTemplateVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 券模板 ID
     */
    private Long id;
    /**
     * 券标题（如"满50减8"）
     */
    private String title;
    /**
     * 1满减 2折扣
     */
    private Integer type;
    /**
     * 满减门槛（分），订单金额达到门槛可用；折扣券为 0
     */
    private Long thresholdCents;
    /**
     * 满减金额（分）；折扣券为 0
     */
    private Long discountCents;
    /**
     * 折扣率整数，85 = 8.5折；满减券为 0
     */
    private Integer discountRate;
    /**
     * 剩余库存（Redis 预扣口径，与秒杀扣减同源）
     */
    private Integer remainStock;
    /**
     * 发放总量
     */
    private Integer totalStock;
    /**
     * 活动开始时间
     */
    private LocalDateTime startTime;
    /**
     * 活动结束时间
     */
    private LocalDateTime endTime;
}