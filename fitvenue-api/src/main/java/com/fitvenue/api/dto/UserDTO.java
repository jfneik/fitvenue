package com.fitvenue.api.dto;

import lombok.Data;

import java.io.Serializable;

/**
 * 用户信息（跨服务传输）：user-service 的 /inner/user/** 接口返回体，
 * 供 order-service（核销加信用分、拼场信用分校验）、venue-service（评价展示用户昵称头像）使用。
 * 只暴露可公开字段，不含密码等敏感信息；雪花 ID 经 JacksonConfig 序列化为字符串。
 */
@Data
public class UserDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 用户 ID（t_user.id，自增主键） */
    private Long id;
    /** 登录名，全局唯一 */
    private String username;
    /** 昵称，展示用 */
    private String nickname;
    /** 手机号 */
    private String phone;
    /** 头像 URL（MinIO 对象地址），可为空 */
    private String avatar;
    /** 角色：USER 普通用户 / ADMIN 管理员 */
    private String role;
    /** 信用分：默认 100，低于 60 禁止发起/加入拼场 */
    private Integer creditScore;
    /** 账号状态：0 禁用 / 1 正常 */
    private Integer status;
}