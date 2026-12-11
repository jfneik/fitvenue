package com.fitvenue.venue.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fitvenue.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 场地实体（t_court）：场馆下的具体场地（如"1号场"），无软删
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("t_court")
public class Court extends BaseEntity {

    /**
     * 运动类型：羽毛球
     */
    public static final String SPORT_BADMINTON = "BADMINTON";
    /**
     * 运动类型：篮球
     */
    public static final String SPORT_BASKETBALL = "BASKETBALL";
    /**
     * 运动类型：网球
     */
    public static final String SPORT_TENNIS = "TENNIS";

    @TableId(type = IdType.AUTO)
    private Long id;

    /**
     * 所属场馆 id（t_venue.id）
     */
    private Long venueId;

    /**
     * 场地名称，如"1号场"
     */
    private String name;

    /**
     * 运动类型：BADMINTON/BASKETBALL/TENNIS
     */
    private String sportType;

    /**
     * 0停用 1启用
     */
    private Integer status;
}