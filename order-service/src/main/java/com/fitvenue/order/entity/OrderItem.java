package com.fitvenue.order.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fitvenue.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDate;
import java.time.LocalTime;

/**
 * 订单明细：一行对应一个被占用的时段（含价格快照）
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("t_order_item")
public class OrderItem extends BaseEntity {

    /**
     * 自增主键（明细属维度数据，按实体规范用 AUTO）
     */
    @TableId(type = IdType.AUTO)
    private Long id;

    /**
     * 所属订单号（t_order.order_no，索引关联）
     */
    private String orderNo;

    /**
     * 时段 ID（t_time_slot.id），锁位/对账的关联键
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
     * 时段日期（下单时刻快照）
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
     * 单价快照（分）：下单时点的时段价格，不受后续调价影响
     */
    private Long priceCents;
}