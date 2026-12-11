package com.fitvenue.venue.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalTime;
import java.util.List;

/**
 * 场馆视图对象：浏览/详情/热门/附近/搜索共用；distanceKm 仅附近场馆接口返回
 */
@Data
public class VenueVO {

    /** 场馆 id */
    private Long id;

    /** 场馆名称（ES 搜索时可能被替换为带 <em> 高亮片段的版本） */
    private String name;

    /** 城市 */
    private String city;

    /** 区县 */
    private String district;

    /** 详细地址 */
    private String address;

    /** 经度 */
    private BigDecimal lng;

    /** 纬度 */
    private BigDecimal lat;

    /** 封面图 URL（MinIO） */
    private String cover;

    /** 简介 */
    private String intro;

    /** 标签列表 */
    private List<String> tags;

    /** 营业开始时间 */
    private LocalTime openTime;

    /** 营业结束时间 */
    private LocalTime closeTime;

    /** 每小时基础价（分） */
    private Long basePriceCents;

    /** 平均评分（1 位小数） */
    private BigDecimal avgScore;

    /** 评价数 */
    private Integer reviewCount;

    /** 0下架 1上架（前端可据此置灰下架场馆） */
    private Integer status;

    /** 距离（公里），仅 nearby 接口填充 */
    private Double distanceKm;
}