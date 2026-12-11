package com.fitvenue.order.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fitvenue.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * 用户持有的优惠券：状态机 0未使用 → 3已锁定(下单中) → 1已使用；3→0 退回；0→2 已过期
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("t_user_coupon")
public class UserCoupon extends BaseEntity {

    /**
     * 状态：未使用（可下单锁定）
     */
    public static final int STATUS_UNUSED = 0;
    /**
     * 状态：已使用（支付成功核销，终态）
     */
    public static final int STATUS_USED = 1;
    /**
     * 状态：已过期（活动结束后的未使用券批量置此态）
     */
    public static final int STATUS_EXPIRED = 2;
    /**
     * 状态：已锁定（下单中占用，支付→已使用 / 关单取消→退回未使用）
     */
    public static final int STATUS_LOCKED = 3;

    /**
     * 自增主键（券实例 ID，订单.coupon_id 指向它）
     */
    @TableId(type = IdType.AUTO)
    private Long id;

    /**
     * 所属券模板 ID（t_coupon_template.id）
     */
    private Long templateId;

    /**
     * 持有用户 ID；与 templateId 组成唯一键 uk_template_user（每人限领 1 张的 DB 兜底）
     */
    private Long userId;

    /**
     * 券状态：0未使用 1已使用 2已过期 3已锁定（推进一律 CAS）
     */
    private Integer status;

    /**
     * 核销订单号（支付成功写入，溯源该券被哪单消耗；退回时清空）
     */
    private String usedOrderNo;

    /**
     * 领取时间（MQ 异步落库时写入）
     */
    private LocalDateTime receivedAt;

    /**
     * 使用时间（核销时写入）
     */
    private LocalDateTime usedAt;
}