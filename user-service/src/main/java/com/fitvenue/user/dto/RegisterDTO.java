package com.fitvenue.user.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 注册请求
 */
@Data
public class RegisterDTO {

    /** 登录名（全局唯一，3-32 位） */
    @NotBlank(message = "用户名不能为空")
    @Size(min = 3, max = 32, message = "用户名长度 3-32 位")
    private String username;

    /** 明文密码（仅传输态，落库前 BCrypt 加密，6-32 位） */
    @NotBlank(message = "密码不能为空")
    @Size(min = 6, max = 32, message = "密码长度 6-32 位")
    private String password;

    /** 昵称（展示用，最长 32 字） */
    @NotBlank(message = "昵称不能为空")
    @Size(max = 32, message = "昵称最长 32 位")
    private String nickname;

    /** 手机号（11 位，验证码发送目标与校验 key 的一部分） */
    @NotBlank(message = "手机号不能为空")
    @Pattern(regexp = "^1\\d{10}$", message = "手机号格式不正确")
    private String phone;

    /** 短信验证码（一次性，Lua 原子比对+删除消费） */
    @NotBlank(message = "验证码不能为空")
    private String code;
}