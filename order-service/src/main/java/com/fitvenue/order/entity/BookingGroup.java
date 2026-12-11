package com.fitvenue.order.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fitvenue.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

/**
 * 拼场团：状态机 0招募中 → 1已成团 / 2已失败(超时未满) / 3已取消
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("t_booking_group")
public class BookingGroup extends BaseEntity {

    /**
     * 团状态常量：招募中（唯一允许支付加入/被关闭的状态）
     */
    public static final int STATUS_FORMING = 0;
    /**
     * 团状态常量：已成团（人数满，时段已确认）
     */
    public static final int STATUS_SUCCESS = 1;
    /**
     * 团状态常量：已失败（到期未满员，触发全额退款）
     */
    public static final int STATUS_FAILED = 2;
    /**
     * 团状态常量：已取消（发起人未支付被关单联动取消）
     */
    public static final int STATUS_CANCELLED = 3;

    /**
     * 雪花主键；对外团号 = String.valueOf(id)（前端与路径参数均用团号）
     */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /**
     * 发起人用户 ID（t_user.id）；本人不能加入自己发起的团
     */
    private Long initiatorId;

    /**
     * 场馆 ID（t_venue.id）
     */
    private Long venueId;

    /**
     * 场馆名称快照，列表页免 Feign 查询
     */
    private String venueName;

    /**
     * 场地 ID（取订单明细第一个时段所属场地，一个团固定一块场地）
     */
    private Long courtId;

    /**
     * 预约日期（整团共享同一批时段）
     */
    private LocalDate slotDate;

    /**
     * 首时段开始时间（快照）
     */
    private LocalTime startTime;

    /**
     * 末时段结束时间（快照）
     */
    private LocalTime endTime;

    /**
     * 拼场标题（如"周三晚羽毛球约战"），最长 64 字
     */
    private String title;

    /**
     * 拼场说明（装备/水平要求等），最长 200 字
     */
    private String note;

    /**
     * 成团所需人数（含发起人），2-20 人
     */
    private Integer needNum;

    /**
     * 已支付人数（发起人支付后为 1；支付事务内 CAS 自增防超员）
     */
    private Integer joinedNum;

    /**
     * 招募截止时间，超时未成团自动失败退款（min(开场前2h, 创建后24h)，保底创建后10min）
     */
    private LocalDateTime expireAt;

    /**
     * 团状态：0招募中 1已成团 2已失败(超时未满) 3已取消(发起人未支付)
     */
    private Integer status;

    /**
     * 团主订单号（时段由团主订单整包锁定；confirmSlots/releaseSlots 按它定位时段）
     */
    private String relatedOrderNo;
}