package com.fitvenue.user.vo;

import lombok.Data;

import java.io.Serializable;

/**
 * 用户信息 VO（不含密码等敏感字段）
 */
@Data
public class UserVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 用户 ID（JacksonConfig 序列化为字符串防前端精度丢失） */
    private Long id;
    /** 登录名 */
    private String username;
    /** 昵称 */
    private String nickname;
    /** 手机号 */
    private String phone;
    /** 头像 URL，可空 */
    private String avatar;
    /** 0未知 1男 2女 */
    private Integer gender;
    /** USER / ADMIN */
    private String role;
    /** 信用分（0-200，默认 100） */
    private Integer creditScore;
}