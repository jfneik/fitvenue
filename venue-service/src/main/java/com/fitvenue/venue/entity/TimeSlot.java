package com.fitvenue.venue.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fitvenue.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDate;
import java.time.LocalTime;

/**
 * 时段实体（t_time_slot）：库存核心表，无软删。
 * 状态机：0可约 → 1锁定(下单待支付) → 2已约(支付/成团)；1/2 → 0(释放)。
 * 并发控制不依赖 version 乐观锁，而是走 status 条件 CAS（WHERE status=0），version 为预留字段。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("t_time_slot")
public class TimeSlot extends BaseEntity {

    @TableId(type = IdType.AUTO)
    private Long id;

    /**
     * 所属场地 id（t_court.id），日历查询键之一
     */
    private Long courtId;

    /**
     * 所属场馆 id（冗余，便于按场馆过滤/校验上架状态）
     */
    private Long venueId;

    /**
     * 时段日期
     */
    private LocalDate slotDate;

    /**
     * 开始时间
     */
    private LocalTime startTime;

    /**
     * 结束时间
     */
    private LocalTime endTime;

    /**
     * 单价（分），生成时段时按动态定价规则计算
     */
    private Long priceCents;

    /**
     * 0可约 1锁定 2已约 3不可用
     */
    private Integer status;

    /**
     * 锁定该时段的订单号（锁定期写入，confirm 后保留，release 时清空）
     */
    private String lockOrderNo;

    /**
     * 乐观锁版本号（预留，实际并发控制靠 status 条件 CAS）
     */
    private Integer version;
}