package com.fitvenue.api.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.io.Serializable;

/**
 * 信用分调整请求（跨服务）：order-service 在核销（+1）、拼场违约（-X）等场景
 * 调用 user-service /inner/user/credit/adjust，user 侧限制下限 0、上限 200。
 */
@Data
public class AdjustCreditDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 目标用户 ID */
    @NotNull(message = "用户ID不能为空")
    private Long userId;

    /** 调整增量，正数加分负数减分 */
    @NotNull(message = "调整值不能为空")
    @Min(value = -100, message = "单次信用分调整不能低于 -100")
    @Max(value = 100, message = "单次信用分调整不能高于 100")
    private Integer delta;

    /** 调整原因（如"订单核销"、"拼场超时未支付"），落库留痕便于追溯 */
    @NotBlank(message = "调整原因不能为空")
    private String reason;
}