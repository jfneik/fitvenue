package com.fitvenue.order.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/**
 * 加入拼场请求
 */
@Data
public class JoinGroupDTO {

    /** 使用的用户优惠券ID（t_user_coupon.id），可不传；门槛按本人 AA 份额判断 */
    private Long couponId;

    /** 幂等键：前端生成的 UUID；同一键只受理一次，防连点重复下单 */
    @NotBlank(message = "requestId 不能为空")
    private String requestId;
}