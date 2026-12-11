package com.fitvenue.venue.vo;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 评价视图对象
 */
@Data
public class ReviewVO {

    /** 评价 id */
    private Long id;

    /** 被评价场馆 id */
    private Long venueId;

    /** 评价人用户 id */
    private Long userId;

    /** 关联订单号 */
    private String orderNo;

    /** 评分 1-5 */
    private Integer score;

    /** 评价内容（可空） */
    private String content;

    /** 创建时间 */
    private LocalDateTime createdAt;
}