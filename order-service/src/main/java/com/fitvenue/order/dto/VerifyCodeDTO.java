package com.fitvenue.order.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/**
 * 核销请求（管理端）
 */
@Data
public class VerifyCodeDTO {

    /** 用户出示的 6 位核销码（Redis checkin:code:{code} → orderNo 反查订单） */
    @NotBlank(message = "核销码不能为空")
    private String code;
}