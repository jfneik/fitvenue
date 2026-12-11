package com.fitvenue.user.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fitvenue.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDate;

/**
 * 运动打卡记录（MySQL 侧留痕；日历/连续天数计算以 Redis BitMap 为主）
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("t_checkin")
public class UserCheckin extends BaseEntity {

    /** 自增主键 */
    @TableId(type = IdType.AUTO)
    private Long id;

    /** 打卡用户 ID；与 checkinDate 组成唯一键（并发重复打卡由它裁决） */
    private Long userId;

    /** 打卡日期（天粒度，一人一天一条） */
    private LocalDate checkinDate;

    /** 打卡时关联的场馆，可空（打卡入口可能不带场馆上下文） */
    private Long venueId;
}