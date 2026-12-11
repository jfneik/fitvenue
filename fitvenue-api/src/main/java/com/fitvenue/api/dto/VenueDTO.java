package com.fitvenue.api.dto;

import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalTime;
import java.util.List;

/**
 * 场馆信息（跨服务传输）：venue-service 的 /inner/venue/{id} 接口返回体，
 * 主要供 order-service 下单时做场馆状态校验（是否上架）与订单快照（场馆名）。
 */
@Data
public class VenueDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 场馆 ID（t_venue.id，自增主键） */
    private Long id;
    /** 场馆名称 */
    private String name;
    /** 城市 */
    private String city;
    /** 区县 */
    private String district;
    /** 详细地址 */
    private String address;
    /** 经度（GEO 附近场馆检索用） */
    private BigDecimal lng;
    /** 纬度 */
    private BigDecimal lat;
    /** 封面图 URL（MinIO） */
    private String cover;
    /** 场馆介绍，最长 500 字 */
    private String intro;
    /** 标签列表（DB 中逗号分隔存储，如 羽毛球,灯光,空调；Feign 传输时已是列表） */
    private List<String> tags;
    /** 营业开始时间，时段生成范围的下界 */
    private LocalTime openTime;
    /** 营业结束时间，时段生成范围的上界 */
    private LocalTime closeTime;
    /** 每小时基础价，单位分（时段价在此基础上按周末/高峰系数浮动） */
    private Long basePriceCents;
    /** 平均评分（0~5，一位小数），评价后聚合更新 */
    private BigDecimal avgScore;
    /** 上架状态：0 下架 / 1 上架 */
    private Integer status;
}