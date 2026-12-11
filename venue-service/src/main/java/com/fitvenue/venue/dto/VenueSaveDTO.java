package com.fitvenue.venue.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalTime;
import java.util.List;

/**
 * 场馆新增/更新请求（管理端）
 */
@Data
public class VenueSaveDTO {

    /** 场馆名称 */
    @NotBlank(message = "场馆名称不能为空")
    @Size(max = 64, message = "场馆名称最长 64 字")
    private String name;

    /** 城市 */
    @NotBlank(message = "城市不能为空")
    @Size(max = 32, message = "城市名最长 32 字")
    private String city;

    /** 区县 */
    @Size(max = 32, message = "区县名最长 32 字")
    private String district;

    /** 详细地址 */
    @NotBlank(message = "地址不能为空")
    @Size(max = 255, message = "地址最长 255 字")
    private String address;

    /** 经度（写入 Redis GEO，附近场馆检索） */
    @NotNull(message = "经度不能为空")
    @DecimalMin(value = "-180.0", message = "经度范围应在 [-180, 180]")
    @DecimalMax(value = "180.0", message = "经度范围应在 [-180, 180]")
    private BigDecimal lng;

    /** 纬度 */
    @NotNull(message = "纬度不能为空")
    @DecimalMin(value = "-85.05", message = "纬度范围应在 [-85.05, 85.05]")
    @DecimalMax(value = "85.05", message = "纬度范围应在 [-85.05, 85.05]")
    private BigDecimal lat;

    /** 封面图 URL（先经 /api/admin/venue/{id}/image 上传取得） */
    @Size(max = 255, message = "封面图地址过长")
    private String cover;

    /** 简介 */
    @Size(max = 1000, message = "简介最长 1000 字")
    private String intro;

    /** 标签列表（落库为逗号分隔字符串） */
    private List<String> tags;

    /** 营业开始时间（时段生成下界） */
    private LocalTime openTime;

    /** 营业结束时间（时段生成上界，不支持跨天营业） */
    private LocalTime closeTime;

    /** 每小时基础价（分），动态定价的基准 */
    @NotNull(message = "每小时基础价不能为空")
    @Min(value = 1, message = "每小时基础价必须大于 0")
    private Long basePriceCents;
}