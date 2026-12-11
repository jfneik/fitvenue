package com.fitvenue.venue.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fitvenue.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 评价实体（t_review）：order_no 唯一键保证一单只能评一次，无软删
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("t_review")
public class Review extends BaseEntity {

    @TableId(type = IdType.AUTO)
    private Long id;

    /**
     * 被评价场馆 id（t_venue.id）
     */
    private Long venueId;

    /**
     * 评价人用户 id（t_user.id）
     */
    private Long userId;

    /**
     * 关联订单号（唯一键 uk_order_no）
     */
    private String orderNo;

    /**
     * 评分 1-5
     */
    private Integer score;

    /**
     * 评价内容
     */
    private String content;
}