package com.fitvenue.venue.vo;

import lombok.Data;

/**
 * 场地视图对象
 */
@Data
public class CourtVO {

    /** 场地 id */
    private Long id;

    /** 所属场馆 id */
    private Long venueId;

    /** 场地名称，如"1号场" */
    private String name;

    /** BADMINTON/BASKETBALL/TENNIS */
    private String sportType;

    /** 0停用 1启用 */
    private Integer status;
}