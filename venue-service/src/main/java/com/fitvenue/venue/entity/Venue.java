package com.fitvenue.venue.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fitvenue.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;
import java.time.LocalTime;

/**
 * 场馆实体（t_venue）：软删除，营业时间决定时段生成范围
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("t_venue")
public class Venue extends BaseEntity {

    @TableId(type = IdType.AUTO)
    private Long id;

    /**
     * 场馆名称（列表/搜索主标题）
     */
    private String name;

    /**
     * 城市（分页精确过滤）
     */
    private String city;

    /**
     * 区县
     */
    private String district;

    /**
     * 详细地址
     */
    private String address;

    /**
     * 经度（GEO 附近场馆用）
     */
    private BigDecimal lng;

    /**
     * 纬度
     */
    private BigDecimal lat;

    /**
     * 封面图 URL（MinIO）
     */
    private String cover;

    /**
     * 简介
     */
    private String intro;

    /**
     * 标签（逗号分隔，如 羽毛球,灯光,空调）
     */
    private String tags;

    /**
     * 营业开始时间（时段生成下界）
     */
    private LocalTime openTime;

    /**
     * 营业结束时间（时段生成上界，不支持跨天营业）
     */
    private LocalTime closeTime;

    /**
     * 每小时基础价（分），动态定价的基准
     */
    private Long basePriceCents;

    /**
     * 平均评分（评价后重算）
     */
    private BigDecimal avgScore;

    /**
     * 评价数
     */
    private Integer reviewCount;

    /**
     * 0下架 1上架
     */
    private Integer status;

    /**
     * 逻辑删除：1=已删
     */
    @TableLogic
    private Integer deleted;
}