package com.fitvenue.user.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 修改个人信息请求
 */
@Data
public class UpdateUserDTO {

    /** 昵称（null 表示不修改） */
    @Size(max = 32, message = "昵称最长 32 位")
    private String nickname;

    /** 头像 URL（MinIO），null 表示不修改 */
    @Size(max = 255, message = "头像地址过长")
    private String avatar;

    /** 性别 0未知 1男 2女，null 表示不修改 */
    @Min(value = 0, message = "性别取值不正确")
    @Max(value = 2, message = "性别取值不正确")
    private Integer gender;
}