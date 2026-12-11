package com.fitvenue.user.vo;

import lombok.Data;

import java.io.Serializable;

/**
 * 登录响应：token + 拍平的用户摘要（前端约定 const { token, ...userInfo } = data）
 */
@Data
public class LoginVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** JWT 访问令牌（HS256，默认 24h 有效） */
    private String token;

    /** 用户 ID（与 UserVO 字段拍平，前端解构 token 后剩余即用户摘要） */
    private Long id;
    /** 登录名 */
    private String username;
    /** 昵称 */
    private String nickname;
    /** 手机号 */
    private String phone;
    /** 头像 URL */
    private String avatar;
    /** 0未知 1男 2女 */
    private Integer gender;
    /** USER / ADMIN */
    private String role;
    /** 信用分 */
    private Integer creditScore;
}