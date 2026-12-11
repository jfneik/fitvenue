package com.fitvenue.order.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fitvenue.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * 拼场团成员（支付成功后写入，唯一键 group_id+user_id 防重复加入）
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("t_group_member")
public class GroupMember extends BaseEntity {

    /**
     * 自增主键
     */
    @TableId(type = IdType.AUTO)
    private Long id;

    /**
     * 所属团 ID（t_booking_group.id，索引；与 userId 组成唯一键防重复加入）
     */
    private Long groupId;

    /**
     * 成员用户 ID（唯一键 group_id+user_id 的一半，DB 层防重入）
     */
    private Long userId;

    /**
     * 成员的支付订单号（t_order.order_no，退款时定位订单）
     */
    private String orderNo;

    /**
     * 成员状态：1已支付 2已退款（拼场失败全额退款后置 2）
     */
    private Integer status;

    /**
     * 支付成功计入成团进度的时间
     */
    private LocalDateTime joinedAt;
}