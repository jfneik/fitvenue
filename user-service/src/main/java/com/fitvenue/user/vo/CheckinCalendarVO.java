package com.fitvenue.user.vo;

import lombok.Data;

import java.io.Serializable;
import java.util.List;

/**
 * 打卡日历响应
 */
@Data
public class CheckinCalendarVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 月份 yyyy-MM（原样回显请求参数） */
    private String month;

    /** 当月已打卡的日期（几号），升序 */
    private List<Integer> days;

    /** 当月累计打卡天数 */
    private Integer totalDays;

    /** 截至 min(今天, 当月末) 的连续打卡天数（可跨月） */
    private Integer streakDays;
}