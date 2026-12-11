package com.fitvenue.order.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fitvenue.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * 优惠券模板：type=1 满减（thresholdCents/discountCents），type=2 折扣（discountRate，85=8.5折）
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("t_coupon_template")
public class CouponTemplate extends BaseEntity {

    /**
     * 券类型：满减券（满 threshold 减 discount）
     */
    public static final int TYPE_FULL_REDUCTION = 1;
    /**
     * 券类型：折扣券（按 discountRate 打折）
     */
    public static final int TYPE_DISCOUNT = 2;

    /**
     * 自增主键（券模板属维度数据）
     */
    @TableId(type = IdType.AUTO)
    private Long id;

    /**
     * 券标题（如"满50减8"），前端直接展示
     */
    private String title;

    /**
     * 券类型：1满减 2折扣
     */
    private Integer type;

    /**
     * 满减门槛（分），订单金额 >= 门槛可用；折扣券为 0
     */
    private Long thresholdCents;

    /**
     * 满减金额（分），不超过订单金额（0 元单兜底）；折扣券为 0
     */
    private Long discountCents;

    /**
     * 折扣率整数（85=8.5折），满减券为 0；合法区间 0<rate<100
     */
    private Integer discountRate;

    /**
     * 发放总量
     */
    private Integer totalStock;

    /**
     * DB 剩余库存（真源；Redis coupon:stock 预扣口径与其由对账任务收敛）
     */
    private Integer remainStock;

    /**
     * 每人限领张数（当前秒杀链路按 1 实现：去重键 + 唯一键各拦一道）
     */
    private Integer perUserLimit;

    /**
     * 活动开始时间，开始前不可领
     */
    private LocalDateTime startTime;

    /**
     * 活动结束时间，结束后不可领/不可用（去重键 TTL 也以此为界）
     */
    private LocalDateTime endTime;

    /**
     * 0下线 1上线
     */
    private Integer status;

    /**
     * 逻辑删除：1已删
     */
    @TableLogic
    private Integer deleted;
}