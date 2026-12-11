package com.fitvenue.venue.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 发表评价请求（登录用户）
 */
@Data
public class ReviewCreateDTO {

    /** 被评价场馆 id */
    @NotNull(message = "场馆ID不能为空")
    private Long venueId;

    /** 关联订单号（Feign 精校验：存在、归属当前用户、已完成、属于该场馆；唯一键保证一单一评） */
    @NotBlank(message = "订单号不能为空")
    private String orderNo;

    /** 评分 1-5 */
    @NotNull(message = "评分不能为空")
    @Min(value = 1, message = "评分最低1分")
    @Max(value = 5, message = "评分最高5分")
    private Integer score;

    /** 评价内容（可空，最长 500 字） */
    @Size(max = 500, message = "评价内容最多500字")
    private String content;
}