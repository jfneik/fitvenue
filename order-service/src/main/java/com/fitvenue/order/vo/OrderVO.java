package com.fitvenue.order.vo;

import lombok.Data;

import java.io.Serializable;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

/**
 * 订单详情 VO
 */
@Data
public class OrderVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 对外订单号 = "FV" + 雪花ID */
    private String orderNo;
    /** 下单用户 ID */
    private Long userId;
    /** 场馆 ID */
    private Long venueId;
    /** 场馆名称快照 */
    private String venueName;
    /** 1直订 2拼场 */
    private Integer type;
    /** 拼场团号（直订为 null） */
    private String groupNo;
    /** 1待支付 2已支付 3已完成 4已取消 5已退款 */
    private Integer status;
    /** 时段原价合计（分） */
    private Long totalAmountCents;
    /** 优惠金额（分） */
    private Long discountAmountCents;
    /** 应付/实付金额（分） */
    private Long payAmountCents;
    /** 占用时段数 */
    private Integer slotCount;
    /** 首时段日期（快照） */
    private LocalDate slotDate;
    /** 首时段开始时间 */
    private LocalTime startTime;
    /** 末时段结束时间 */
    private LocalTime endTime;
    /** 支付截止时间（前端倒计时依据） */
    private LocalDateTime payTimeoutAt;
    /** 支付成功时间 */
    private LocalDateTime paidAt;
    /** 完成（核销/自动完成）时间 */
    private LocalDateTime completedAt;
    /** 下单时间 */
    private LocalDateTime createdAt;
    /** 时段明细（详情/核销场景返回） */
    private List<OrderItemVO> items;
}