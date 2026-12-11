package com.fitvenue.user.controller;

import com.fitvenue.common.result.Result;
import com.fitvenue.user.dto.CodeDTO;
import com.fitvenue.user.dto.LoginDTO;
import com.fitvenue.user.dto.RegisterDTO;
import com.fitvenue.user.service.AuthService;
import com.fitvenue.user.vo.LoginVO;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 认证接口：验证码 / 注册 / 登录（白名单接口，无需登录）
 */
@RestController
@RequestMapping("/api/user")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;

    /**
     * 发送登录/注册验证码（模拟短信；白名单接口）。演示实现把验证码直接返回给前端
     */
    @PostMapping("/code")
    public Result<String> sendCode(@Valid @RequestBody CodeDTO dto) {
        return Result.ok(authService.sendCode(dto));
    }

    /**
     * 注册：校验手机验证码（一次性），BCrypt 加密存储，用户名唯一
     */
    @PostMapping("/register")
    public Result<Void> register(@Valid @RequestBody RegisterDTO dto) {
        authService.register(dto);
        return Result.ok();
    }

    /**
     * 登录：用户名+密码（BCrypt 校验），成功签发 JWT 并返回用户摘要
     */
    @PostMapping("/login")
    public Result<LoginVO> login(@Valid @RequestBody LoginDTO dto) {
        return Result.ok(authService.login(dto));
    }
}