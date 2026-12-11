package com.fitvenue.user.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/**
 * 登录请求
 */
@Data
public class LoginDTO {

    /** 登录名 */
    @NotBlank(message = "用户名不能为空")
    private String username;

    /** 明文密码（仅传输态，服务端 BCrypt 校验） */
    @NotBlank(message = "密码不能为空")
    private String password;
}