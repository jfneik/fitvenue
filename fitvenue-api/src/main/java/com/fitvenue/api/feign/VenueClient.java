package com.fitvenue.api.feign;

import com.fitvenue.api.dto.LockSlotsDTO;
import com.fitvenue.api.dto.SlotDTO;
import com.fitvenue.api.dto.VenueDTO;
import com.fitvenue.common.result.Result;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;

/**
 * 场馆服务 Feign 客户端（Nacos 服务名 fitvenue-venue，接口前缀 /inner/**）。
 * 交易关键链路的核心依赖：下单的价格快照与库存锁定都经过这里；
 * 约定所有方法返回 Result 外壳，调用方用 JsonUtils.getData 解包，
 * 服务不可用时由 fallbackFactory fail-fast（锁位失败宁可让用户重试也不能静默丢库存）。
 * 对应服务端 InnerVenueController，鉴权只走 X-Inner-Token。
 */
@FeignClient(name = "fitvenue-venue", contextId = "venueClient", fallbackFactory = VenueClientFallbackFactory.class)
public interface VenueClient {

    /**
     * 查询场馆详情：下单前校验场馆状态（已下架不可下单）、订单快照取场馆名
     */
    @GetMapping("/inner/venue/{id}")
    Result<VenueDTO> getVenue(@PathVariable("id") Long id);

    /**
     * 批量查询时段（价格快照）：校验时段存在且可约，取 price_cents 累加出订单总价；
     * 时段被抢等业务失败由远程以错误码返回（SLOT_NOT_FOUND/SLOT_CONFLICT），解包时透传
     */
    @PostMapping("/inner/slots/batch")
    Result<List<SlotDTO>> listSlots(@RequestBody List<Long> slotIds);

    /**
     * 锁定时段：Lua 预扣 Redis 状态位（挡并发量）+ DB CAS 更新（Seata 分支事务）；
     * 失败时远程抛 BusinessException，经全局事务回滚订单/券，Redis 由 TTL 自愈
     */
    @PostMapping("/inner/slots/lock")
    Result<Void> lockSlots(@RequestBody LockSlotsDTO dto);

    /**
     * 锁定(1) → 已约(2)：支付成功/拼场成团后调用，按 lock_order_no 定位时段
     */
    @PostMapping("/inner/slots/confirm")
    Result<Void> confirmSlots(@RequestParam("orderNo") String orderNo);

    /**
     * 释放时段：锁定或已约 → 可约（关单/取消/拼场失败退款），
     * 同时清理 lock_order_no、复位 Redis、删日历缓存
     */
    @PostMapping("/inner/slots/release")
    Result<Void> releaseSlots(@RequestParam("orderNo") String orderNo);
}