package com.fitvenue.venue.controller;

import com.fitvenue.common.result.Result;
import com.fitvenue.venue.service.SlotService;
import com.fitvenue.venue.vo.SlotVO;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

/**
 * 时段浏览接口（公开）：场地某天的时段日历（缓存）
 */
@RestController
@RequestMapping("/api/court")
@RequiredArgsConstructor
public class SlotController {

    private final SlotService slotService;

    /**
     * 时段日历：?date=yyyy-MM-dd；未传默认查当天
     */
    @GetMapping("/{courtId}/slots")
    public Result<List<SlotVO>> slots(@PathVariable("courtId") Long courtId,
                                      @RequestParam(value = "date", required = false)
                                      @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return Result.ok(slotService.getCalendar(courtId, date == null ? LocalDate.now() : date));
    }
}