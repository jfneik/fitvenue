package com.fitvenue.order.vo;

import lombok.Data;

import java.io.Serializable;
import java.time.LocalDate;
import java.time.LocalTime;

/**
 * 订单明细 VO
 */
@Data
public class OrderItemVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 时段 ID（t_time_slot.id）
     */
    private Long slotId;
    /**
     * 场地 ID
     */
    private Long courtId;
    /**
     * 场地名称快照
     */
    private String courtName;
    /**
     * 时段日期
     */
    private LocalDate slotDate;
    /**
     * 时段开始时间
     */
    private LocalTime startTime;
    /**
     * 时段结束时间
     */
    private LocalTime endTime;
    /**
     * 单价快照（分）
     */
    private Long priceCents;
}