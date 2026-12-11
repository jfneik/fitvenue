package com.fitvenue.venue.controller;

import com.fitvenue.api.dto.LockSlotsDTO;
import com.fitvenue.api.dto.SlotDTO;
import com.fitvenue.api.dto.VenueDTO;
import com.fitvenue.common.result.Result;
import com.fitvenue.venue.service.SlotService;
import com.fitvenue.venue.service.VenueService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 内部接口：仅供 order-service 通过 Feign 调用（网关拒绝外部访问 /inner/**，过滤器只校验 X-Inner-Token）。
 * 方法签名与 com.fitvenue.api.feign.VenueClient 契约一一对应。
 */
@Slf4j
@RestController
@RequestMapping("/inner")
@RequiredArgsConstructor
public class InnerVenueController {

    private final VenueService venueService;
    private final SlotService slotService;

    /** 场馆详情（下单展示与校验） */
    @GetMapping("/venue/{id}")
    public Result<VenueDTO> getVenue(@PathVariable("id") Long id) {
        return Result.ok(venueService.getVenueDTO(id));
    }

    /** 批量查时段（下单价格快照） */
    @PostMapping("/slots/batch")
    public Result<List<SlotDTO>> listSlots(@RequestBody List<Long> slotIds) {
        return Result.ok(slotService.listSlotsBatch(slotIds));
    }

    /** 锁位：Lua 预扣 + DB CAS（Seata 分支事务），失败抛 BusinessException 触发全局回滚 */
    @PostMapping("/slots/lock")
    public Result<Void> lockSlots(@Valid @RequestBody LockSlotsDTO dto) {
        slotService.lockSlots(dto);
        return Result.ok();
    }

    /** 锁定 → 已约（支付成功/成团后调用） */
    @PostMapping("/slots/confirm")
    public Result<Void> confirmSlots(@RequestParam("orderNo") String orderNo) {
        slotService.confirmSlots(orderNo);
        return Result.ok();
    }

    /** 释放（关单/取消/拼场失败退款时调用，幂等） */
    @PostMapping("/slots/release")
    public Result<Void> releaseSlots(@RequestParam("orderNo") String orderNo) {
        slotService.releaseSlots(orderNo);
        return Result.ok();
    }
}