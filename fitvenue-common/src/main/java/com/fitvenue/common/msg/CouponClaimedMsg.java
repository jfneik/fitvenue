package com.fitvenue.common.msg;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/**
 * 领券成功消息（秒杀削峰：Redis Lua 预扣成功后只发消息，落库交给消费者异步完成，
 * 接口立即返回"领取处理中"，把 DB 写入压力从秒杀瞬间摊平到之后）。
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class CouponClaimedMsg implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 券模板 ID，消费者据此扣减 t_coupon_template.remain_stock 并写入 t_user_coupon */
    private Long templateId;
    /** 领取用户 ID，t_user_coupon 唯一键(template_id,user_id)兜底防重的另一半 */
    private Long userId;
}