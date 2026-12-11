package com.fitvenue.order.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fitvenue.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

/**
 * 预约订单：状态机 1待支付 → 2已支付 → 3已完成(核销)；1→4已取消(超时/用户取消)；2→5已退款(拼场失败)
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("t_order")
public class Order extends BaseEntity {

    /**
     * 订单类型：1直订 2拼场
     */
    public static final int TYPE_DIRECT = 1;
    public static final int TYPE_GROUP = 2;

    /**
     * 状态：待支付（唯一允许支付/取消/关单推进的初始状态）
     */
    public static final int STATUS_UNPAID = 1;
    /**
     * 状态：已支付（直订时段已约；拼场单等待成团确认）
     */
    public static final int STATUS_PAID = 2;
    /**
     * 状态：已完成（到场核销或开场 6h 后自动完成）
     */
    public static final int STATUS_COMPLETED = 3;
    /**
     * 状态：已取消（用户主动取消或超时关单）
     */
    public static final int STATUS_CANCELLED = 4;
    /**
     * 状态：已退款（拼场失败全额退款）
     */
    public static final int STATUS_REFUNDED = 5;

    /**
     * 雪花主键（交易对象用 ASSIGN_ID，见 docs/design.md 实体与状态）
     */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /**
     * 对外订单号 = "FV" + 雪花ID（锁位/确认/释放时段的业务关联键）
     */
    private String orderNo;

    /**
     * 下单用户 ID，支付/取消/详情的归属校验依据
     */
    private Long userId;

    /**
     * 场馆 ID
     */
    private Long venueId;

    /**
     * 场馆名称快照（防止场馆改名影响历史订单展示）
     */
    private String venueName;

    /**
     * 订单类型：1直订 2拼场
     */
    private Integer type;

    /**
     * 拼场团ID（type=2 时有值；团主订单在创建团后回填，成员订单创建时即携带）
     */
    private Long groupId;

    /**
     * 订单状态：1待支付 2已支付 3已完成 4已取消 5已退款（推进一律走 WHERE status=? 的 CAS）
     */
    private Integer status;

    /**
     * 时段原价合计（分），优惠前金额
     */
    private Long totalAmountCents;

    /**
     * 优惠金额（分），使用优惠券时 = 券计算出的优惠额
     */
    private Long discountAmountCents;

    /**
     * 应付/实付金额（分）= total - discount，下限 0
     */
    private Long payAmountCents;

    /**
     * 使用的用户优惠券ID（t_user_coupon.id），未用券为 null
     */
    private Long couponId;

    /**
     * 占用时段数（明细行数冗余，便于列表展示）
     */
    private Integer slotCount;

    /**
     * 首末时段快照，便于列表展示
     */
    private LocalDate slotDate;

    /**
     * 首时段开始时间（快照，slots 排序后的最小值）
     */
    private LocalTime startTime;

    /**
     * 末时段结束时间（快照，slots 排序后的最大值；自动完成任务的判断依据之一）
     */
    private LocalTime endTime;

    /**
     * 支付截止时间，超时自动关单（下单时 = now + pay-timeout-minutes；延迟消息与其对齐）
     */
    private LocalDateTime payTimeoutAt;

    /**
     * 支付成功时间（CAS 推进 1→2 时写入）
     */
    private LocalDateTime paidAt;

    /**
     * 完成（核销/自动完成）时间
     */
    private LocalDateTime completedAt;

    /**
     * 逻辑删除：1已删（MP 自动拼接 deleted=0 条件）
     */
    @TableLogic
    private Integer deleted;
}