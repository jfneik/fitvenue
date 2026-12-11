package com.fitvenue.order.vo;

import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 我的优惠券 VO（含模板信息与按订单金额计算的优惠额）
 */
@Data
public class UserCouponVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 用户券 ID（下单时 couponId 传的就是它）
     */
    private Long id;
    /**
     * 所属券模板 ID
     */
    private Long templateId;
    /**
     * 券标题
     */
    private String title;
    /**
     * 1满减 2折扣
     */
    private Integer type;
    /**
     * 满减门槛（分）；折扣券为 0
     */
    private Long thresholdCents;
    /**
     * 满减金额（分）；折扣券为 0
     */
    private Long discountCents;
    /**
     * 折扣率整数（85=8.5折）；满减券为 0
     */
    private Integer discountRate;
    /**
     * 0未使用 1已使用 2已过期 3已锁定
     */
    private Integer status;
    /**
     * 领取时间
     */
    private LocalDateTime receivedAt;
    /**
     * 使用时间
     */
    private LocalDateTime usedAt;
    /**
     * 活动开始时间
     */
    private LocalDateTime startTime;
    /**
     * 活动结束时间
     */
    private LocalDateTime endTime;
    /**
     * 针对 usable 接口：按传入订单金额计算的优惠金额（分）
     */
    private Long matchedDiscountCents;
    /**
     * usable 接口：是否为最优推荐
     */
    private Boolean best;
}