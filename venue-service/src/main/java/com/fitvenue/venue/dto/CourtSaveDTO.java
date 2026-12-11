package com.fitvenue.venue.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 场地新增请求（管理端）
 */
@Data
public class CourtSaveDTO {

    /** 所属场馆 id（须已存在） */
    @NotNull(message = "场馆ID不能为空")
    private Long venueId;

    /** 场地名称，如"1号场" */
    @NotBlank(message = "场地名称不能为空")
    @Size(max = 64, message = "场地名称最长 64 字")
    private String name;

    /** 运动类型：BADMINTON/BASKETBALL/TENNIS */
    @NotBlank(message = "运动类型不能为空")
    @Pattern(regexp = "BADMINTON|BASKETBALL|TENNIS", message = "运动类型仅支持 BADMINTON/BASKETBALL/TENNIS")
    private String sportType;
}