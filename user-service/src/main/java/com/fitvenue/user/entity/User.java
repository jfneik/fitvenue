package com.fitvenue.user.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fitvenue.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 用户实体（t_user）：认证主体与信用分载体
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("t_user")
public class User extends BaseEntity {

    /** 自增主键 */
    @TableId(type = IdType.AUTO)
    private Long id;

    /** 登录名，全局唯一（并发注册由唯一键兜底） */
    private String username;

    /** BCrypt 密文 */
    private String password;

    /** 昵称（展示用，最长 32 字） */
    private String nickname;

    /** 手机号（验证码发送目标） */
    private String phone;

    /** 头像 URL（MinIO 对象地址），可空 */
    private String avatar;

    /** 0未知 1男 2女 */
    private Integer gender;

    /** USER / ADMIN */
    private String role;

    /** 信用分：核销 +1，违约扣减，下限 0 上限 200 */
    private Integer creditScore;

    /** 0禁用 1正常 */
    private Integer status;

    /** 逻辑删除：1已删 */
    @TableLogic
    private Integer deleted;
}