package com.fitvenue.venue.vo;

import com.fitvenue.venue.entity.TimeSlot;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalTime;

/**
 * 时段日历视图对象：含状态文案，便于前端直接渲染
 */
@Data
public class SlotVO {

    /** 时段 id */
    private Long id;

    /** 所属场地 id */
    private Long courtId;

    /** 所属场馆 id */
    private Long venueId;

    /** 时段日期 */
    private LocalDate slotDate;

    /** 开始时间（整点） */
    private LocalTime startTime;

    /** 结束时间（startTime + 1 小时） */
    private LocalTime endTime;

    /** 单价（分） */
    private Long priceCents;

    /** 0可约 1锁定 2已约 3不可用 */
    private Integer status;

    /** 状态文案：可约/已锁定/已预约/不可用 */
    private String statusText;

    /**
     * 时段实体 → 日历 VO：status 翻译为中文文案（null/未知状态兜底为"未知"），
     * 供前端免维护状态映射直接渲染
     */
    public static SlotVO of(TimeSlot slot) {
        SlotVO vo = new SlotVO();
        vo.setId(slot.getId());
        vo.setCourtId(slot.getCourtId());
        vo.setVenueId(slot.getVenueId());
        vo.setSlotDate(slot.getSlotDate());
        vo.setStartTime(slot.getStartTime());
        vo.setEndTime(slot.getEndTime());
        vo.setPriceCents(slot.getPriceCents());
        vo.setStatus(slot.getStatus());
        int status = slot.getStatus() == null ? -1 : slot.getStatus();
        vo.setStatusText(switch (status) {
            case 0 -> "可约";
            case 1 -> "已锁定";
            case 2 -> "已预约";
            case 3 -> "不可用";
            default -> "未知";
        });
        return vo;
    }
}