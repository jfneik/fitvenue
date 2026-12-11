package com.fitvenue.api.dto;

import lombok.Data;

import java.io.Serializable;
import java.time.LocalDate;
import java.time.LocalTime;

/**
 * 时段信息（跨服务传输）：order-service 下单时的价格快照来源——
 * 通过 /inner/slots/batch 查询所选时段，校验存在性与可约状态，并按 priceCents 累加计算订单总价；
 * 下单明细 t_order_item 的场地名/时间/单价均取自此 DTO（快照，不受后续调价影响）。
 */
@Data
public class SlotDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 时段 ID（t_time_slot.id，自增主键），下单明细与锁位的主要标识 */
    private Long id;
    /** 所属场地 ID */
    private Long courtId;
    /** 场地名称（如"1号场"），订单明细快照用 */
    private String courtName;
    /** 所属场馆 ID */
    private Long venueId;
    /** 场馆名称，订单明细快照用 */
    private String venueName;
    /** 时段日期 */
    private LocalDate slotDate;
    /** 开始时间 */
    private LocalTime startTime;
    /** 结束时间 */
    private LocalTime endTime;
    /** 该时段单价，单位分 */
    private Long priceCents;
    /** 0可约 1锁定 2已约 3不可用 */
    private Integer status;
}