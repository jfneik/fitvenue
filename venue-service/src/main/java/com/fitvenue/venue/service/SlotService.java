package com.fitvenue.venue.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.fitvenue.api.dto.LockSlotsDTO;
import com.fitvenue.api.dto.SlotDTO;
import com.fitvenue.common.constant.MqConstants;
import com.fitvenue.common.constant.RedisKeyConstants;
import com.fitvenue.common.exception.BusinessException;
import com.fitvenue.common.msg.CalendarEvictMsg;
import com.fitvenue.common.result.ErrorCode;
import com.fitvenue.common.util.JsonUtils;
import com.fitvenue.venue.entity.Court;
import com.fitvenue.venue.entity.TimeSlot;
import com.fitvenue.venue.entity.Venue;
import com.fitvenue.venue.mapper.CourtMapper;
import com.fitvenue.venue.mapper.TimeSlotMapper;
import com.fitvenue.venue.mapper.VenueMapper;
import com.fitvenue.venue.vo.SlotVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.apache.rocketmq.spring.core.RocketMQTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 时段服务：抢场锁位（Lua 预扣 + DB CAS，Seata 分支事务）、支付确认、释放、时段日历缓存、内部批量查询。
 * Redis 状态位："1"可约（TTL 2h） "2"锁定（TTL 35min） "3"已约（TTL 7 天，防 key 无限累积）
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SlotService {

    /** 锁定状态位 TTL：35 分钟（2100s），须覆盖支付超时时间；Seata 回滚后的孤儿锁靠它自愈 */
    private static final long LOCK_TTL_SECONDS = 35 * 60L;

    /** 释放/复位后状态位 TTL：2 小时 */
    private static final long RELEASE_TTL_SECONDS = 2 * 60 * 60L;

    /** 日历缓存过去日期 TTL：60 秒 */
    private static final long CALENDAR_PAST_TTL_SECONDS = 60L;

    /** 抢场 Lua 脚本：判定 + 预扣原子执行（classpath:lua/slot_lock.lua） */
    private final DefaultRedisScript<Long> lockScript = createLockScript();

    private static DefaultRedisScript<Long> createLockScript() {
        DefaultRedisScript<Long> script = new DefaultRedisScript<>();
        script.setLocation(new ClassPathResource("lua/slot_lock.lua"));
        script.setResultType(Long.class);
        return script;
    }

    private final TimeSlotMapper timeSlotMapper;
    private final CourtMapper courtMapper;
    private final VenueMapper venueMapper;
    private final StringRedisTemplate stringRedisTemplate;
    private final RocketMQTemplate rocketMQTemplate;

    /**
     * 抢场锁位（订单下单时 Feign 调用）。
     * 流程：DB 校验 → Lua 原子预扣 Redis 状态位（挡量） → DB CAS 更新（防超卖） → 日历缓存删除 + 延迟双删。
     * 事务说明：方法仅加 @Transactional —— Seata AT 分支事务靠数据源代理自动加入订单侧的全局事务，
     * 无需 @GlobalTransactional（那是订单侧发起者的注解）；本方法抛异常即分支回滚并触发全局回滚。
     */
    @Transactional(rollbackFor = Exception.class)
    public void lockSlots(LockSlotsDTO dto) {
        // 1. DB 查时段并校验
        List<Long> slotIds = dto.getSlotIds().stream().distinct().toList();
        List<TimeSlot> slots = timeSlotMapper.selectBatchIds(slotIds);
        if (slots.size() != slotIds.size()) {
            throw new BusinessException(ErrorCode.SLOT_NOT_FOUND);
        }
        LocalDate today = LocalDate.now();
        LocalTime now = LocalTime.now();
        for (TimeSlot slot : slots) {
            if (slot.getSlotDate() == null || slot.getSlotDate().isBefore(today)) {
                throw new BusinessException(ErrorCode.SLOT_EXPIRED);
            }
            if (slot.getStatus() == null || slot.getStatus() != 0) {
                throw new BusinessException(ErrorCode.SLOT_CONFLICT);
            }
            // 当天已经开始的时段（开始时间不晚于当前时间）→ 已过期，禁止下单
            if (slot.getSlotDate().isEqual(today)
                    && (slot.getStartTime() == null || !slot.getStartTime().isAfter(now))) {
                throw new BusinessException(ErrorCode.SLOT_EXPIRED);
            }
        }
        // 校验时段所属场馆均为上架状态
        Set<Long> venueIds = slots.stream().map(TimeSlot::getVenueId).collect(Collectors.toSet());
        for (Long venueId : venueIds) {
            Venue venue = venueMapper.selectById(venueId);
            if (venue == null || venue.getStatus() == null || venue.getStatus() != 1) {
                throw new BusinessException(ErrorCode.VENUE_CLOSED);
            }
        }
        // 2. Lua 原子预扣 Redis 状态位：任一时段已被锁定/已约则返回 0（Redis 挡量，先拒绝大部分无效请求）
        List<String> keys = slotIds.stream()
                .map(id -> String.format(RedisKeyConstants.SLOT_STATUS, id))
                .toList();
        Long ok = stringRedisTemplate.execute(lockScript, keys, String.valueOf(LOCK_TTL_SECONDS));
        if (ok == null || ok != 1L) {
            throw new BusinessException(ErrorCode.SLOT_CONFLICT);
        }
        // 3. DB CAS：仅当所有时段仍为可约时更新为锁定，影响行数不足或异常时按真实 DB 状态修复 Redis
        int affected;
        try {
            affected = timeSlotMapper.update(null, new LambdaUpdateWrapper<TimeSlot>()
                    .in(TimeSlot::getId, slotIds)
                    .eq(TimeSlot::getStatus, 0)
                    .set(TimeSlot::getStatus, 1)
                    .set(TimeSlot::getLockOrderNo, dto.getOrderNo())
                    .set(TimeSlot::getUpdatedAt, LocalDateTime.now()));
        } catch (RuntimeException e) {
            restoreRedisStatusFromDb(slotIds, keys);
            throw e;
        }
        if (affected != slotIds.size()) {
            restoreRedisStatusFromDb(slotIds, keys);
            log.warn("锁位 CAS 失败，已按 DB 状态恢复 Redis orderNo={}, slotIds={}", dto.getOrderNo(), slotIds);
            throw new BusinessException(ErrorCode.SLOT_CONFLICT);
        }
        // 4. 日历缓存：立即删除 + 延迟双删
        evictCalendarCache(slots);
        log.info("锁位成功 orderNo={}, slotIds={}", dto.getOrderNo(), slotIds);
    }

    /**
     * 确认占用（支付成功/成团后调用）：锁定(1) → 已约(2)，Redis "2"→"3"（终态不设 TTL）。
     */
    @Transactional(rollbackFor = Exception.class)
    public void confirmSlots(String orderNo) {
        // 先查出该订单锁定的时段（confirm 只改 status 不清 lock_order_no，此处先查以便回写 Redis 与删缓存）
        List<TimeSlot> slots = timeSlotMapper.selectList(new LambdaQueryWrapper<TimeSlot>()
                .eq(TimeSlot::getLockOrderNo, orderNo));
        int affected = timeSlotMapper.update(null, new LambdaUpdateWrapper<TimeSlot>()
                .eq(TimeSlot::getLockOrderNo, orderNo)
                .eq(TimeSlot::getStatus, 1)
                .set(TimeSlot::getStatus, 2)
                .set(TimeSlot::getUpdatedAt, LocalDateTime.now()));
        if (affected == 0) {
            // 幂等判定：确认响应丢失后重试支付/成团会再次调用——若时段已全部为已约(2)
            // 且仍归属本订单，说明此前已确认成功，本次幂等返回；否则才是真正的状态错误
            Long done = timeSlotMapper.selectCount(new LambdaQueryWrapper<TimeSlot>()
                    .eq(TimeSlot::getLockOrderNo, orderNo)
                    .eq(TimeSlot::getStatus, 2));
            if (done == null || done == 0) {
                throw new BusinessException(ErrorCode.ORDER_STATUS_ERROR);
            }
            log.info("时段确认幂等命中（此前已确认成功）orderNo={}", orderNo);
        }
        // Redis "2"→"3"（已约终态，TTL 7 天防 key 无限累积）；Redis 不受 Seata 管理，失败仅告警，slotReconcileJob 兜底对账
        for (TimeSlot slot : slots) {
            try {
                stringRedisTemplate.opsForValue().set(String.format(RedisKeyConstants.SLOT_STATUS, slot.getId()),
                        "3", Duration.ofDays(7));
            } catch (Exception e) {
                log.error("confirm 回写 Redis 状态位失败 orderNo={}, slotId={}", orderNo, slot.getId(), e);
            }
        }
        evictCalendarCache(slots);
        log.info("时段确认成功 orderNo={}, count={}", orderNo, affected);
    }

    /**
     * 释放（关单/取消/拼场失败退款时调用）：锁定或已约 → 可约(0)，清空 lock_order_no，Redis 复位 "1"（TTL 2h）。
     * 幂等：查不到或无满足条件的行时直接返回成功。
     */
    @Transactional(rollbackFor = Exception.class)
    public void releaseSlots(String orderNo) {
        // 先查出该订单占用的时段（update 会清空 lock_order_no，必须先查）
        List<TimeSlot> slots = timeSlotMapper.selectList(new LambdaQueryWrapper<TimeSlot>()
                .eq(TimeSlot::getLockOrderNo, orderNo)
                .in(TimeSlot::getStatus, List.of(1, 2)));
        int affected = timeSlotMapper.update(null, new LambdaUpdateWrapper<TimeSlot>()
                .eq(TimeSlot::getLockOrderNo, orderNo)
                .in(TimeSlot::getStatus, List.of(1, 2))
                .set(TimeSlot::getStatus, 0)
                .set(TimeSlot::getLockOrderNo, null)
                .set(TimeSlot::getUpdatedAt, LocalDateTime.now()));
        if (affected == 0) {
            // 重复释放（消息重试/并发关单）：幂等返回成功
            log.info("时段释放幂等命中，无需处理 orderNo={}", orderNo);
            return;
        }
        // Redis 复位 "1"（可约，TTL 2h）；失败仅告警，slotReconcileJob 兜底对账
        for (TimeSlot slot : slots) {
            try {
                stringRedisTemplate.opsForValue().set(String.format(RedisKeyConstants.SLOT_STATUS, slot.getId()),
                        "1", Duration.ofSeconds(RELEASE_TTL_SECONDS));
            } catch (Exception e) {
                log.error("release 复位 Redis 状态位失败 orderNo={}, slotId={}", orderNo, slot.getId(), e);
            }
        }
        evictCalendarCache(slots);
        log.info("时段释放成功 orderNo={}, count={}", orderNo, affected);
    }

    /**
     * 时段日历（公开接口）：Cache-Aside。
     * 缓存里保存原始列表；返回前对"今天"过滤掉已经开始（含正在进行）的时段，
     * 这样同一份缓存随时间推移也不会继续返回已过期时段。
     * TTL：到该日期 23:59:59 再加 2 小时；过去日期/空结果 TTL 60s。
     */
    public List<SlotVO> getCalendar(Long courtId, LocalDate date) {
        String key = String.format(RedisKeyConstants.SLOT_CALENDAR, courtId, date.toString());
        // 1. 命中缓存直接返回（缓存损坏则降级查库）
        String cached = null;
        try {
            cached = stringRedisTemplate.opsForValue().get(key);
        } catch (Exception e) {
            log.warn("读取时段日历缓存失败 key={}", key, e);
        }
        if (cached != null) {
            try {
                List<SlotVO> cachedList = List.of(JsonUtils.parse(cached, SlotVO[].class));
                return filterStartedSlots(cachedList, date);
            } catch (Exception e) {
                log.warn("时段日历缓存反序列化失败，降级查库 key={}", key, e);
            }
        }
        // 2. miss 查 DB：该场地当天按时段开始时间升序
        List<TimeSlot> slots = timeSlotMapper.selectList(new LambdaQueryWrapper<TimeSlot>()
                .eq(TimeSlot::getCourtId, courtId)
                .eq(TimeSlot::getSlotDate, date)
                .orderByAsc(TimeSlot::getStartTime));
        List<SlotVO> voList = slots.stream().map(SlotVO::of).toList();
        // 3. 回填缓存：TTL = 到该日期 23:59:59 再 +2h；过去日期/空结果 TTL 60s
        try {
            long ttl;
            if (date.isBefore(LocalDate.now())) {
                ttl = CALENDAR_PAST_TTL_SECONDS;
            } else {
                ttl = Math.max(CALENDAR_PAST_TTL_SECONDS,
                        Duration.between(LocalDateTime.now(), date.atTime(23, 59, 59).plusHours(2)).getSeconds());
            }
            // 空日历只缓存 60s，避免场地刚启用/生成失败时长时间读不到时段
            if (voList.isEmpty()) {
                ttl = CALENDAR_PAST_TTL_SECONDS;
            }
            stringRedisTemplate.opsForValue().set(key, JsonUtils.toJson(voList), Duration.ofSeconds(ttl));
        } catch (Exception e) {
            log.warn("回填时段日历缓存失败 key={}", key, e);
        }
        return filterStartedSlots(voList, date);
    }

    /**
     * 过滤"今天"已经开始（开始时间 <= 当前时间）的时段；其他日期原样返回。
     * 缓存存原始列表、读取时过滤，避免缓存把已过期时段锁在结果里。
     */
    private List<SlotVO> filterStartedSlots(List<SlotVO> slots, LocalDate date) {
        if (!date.equals(LocalDate.now()) || slots.isEmpty()) {
            return slots;
        }
        LocalTime now = LocalTime.now();
        return slots.stream()
                .filter(s -> s.getStartTime() != null && s.getStartTime().isAfter(now))
                .toList();
    }

    /**
     * 内部批量查询时段（下单价格快照）：补齐场地名与场馆名。
     */
    public List<SlotDTO> listSlotsBatch(List<Long> slotIds) {
        if (slotIds == null || slotIds.isEmpty()) {
            return Collections.emptyList();
        }
        List<TimeSlot> slots = timeSlotMapper.selectBatchIds(slotIds);
        if (slots.isEmpty()) {
            return Collections.emptyList();
        }
        Set<Long> courtIds = slots.stream().map(TimeSlot::getCourtId).collect(Collectors.toSet());
        Set<Long> venueIds = slots.stream().map(TimeSlot::getVenueId).collect(Collectors.toSet());
        Map<Long, String> courtNames = courtMapper.selectBatchIds(courtIds).stream()
                .collect(Collectors.toMap(Court::getId, Court::getName));
        Map<Long, Venue> venues = venueMapper.selectBatchIds(venueIds).stream()
                .collect(Collectors.toMap(Venue::getId, Function.identity()));
        return slots.stream().map(slot -> {
            SlotDTO dto = new SlotDTO();
            dto.setId(slot.getId());
            dto.setCourtId(slot.getCourtId());
            dto.setCourtName(courtNames.get(slot.getCourtId()));
            dto.setVenueId(slot.getVenueId());
            Venue venue = venues.get(slot.getVenueId());
            dto.setVenueName(venue == null ? null : venue.getName());
            dto.setSlotDate(slot.getSlotDate());
            dto.setStartTime(slot.getStartTime());
            dto.setEndTime(slot.getEndTime());
            dto.setPriceCents(slot.getPriceCents());
            dto.setStatus(slot.getStatus());
            return dto;
        }).toList();
    }

    /**
     * 删除受影响 (courtId, date) 的日历缓存，并发送 1s 延迟消息做"延迟双删"。
     * 说明：Redis 不受 Seata 管理——全局回滚后 Lua 预扣留下的孤儿 Redis 锁，
     * 靠锁定位 35min TTL 自然过期 + slotReconcileJob 定时对账自愈；
     * 延迟双删则清除并发读在"删后写前"回填的旧缓存。
     */
    private void restoreRedisStatusFromDb(List<Long> slotIds, List<String> keys) {
        try {
            List<TimeSlot> current = timeSlotMapper.selectBatchIds(slotIds);
            Map<Long, Integer> statusMap = current.stream()
                    .collect(Collectors.toMap(TimeSlot::getId, s -> s.getStatus() == null ? 0 : s.getStatus(), (a, b) -> a));
            for (Long slotId : slotIds) {
                String key = String.format(RedisKeyConstants.SLOT_STATUS, slotId);
                int status = statusMap.getOrDefault(slotId, 0);
                if (status == 2) {
                    stringRedisTemplate.opsForValue().set(key, "3", Duration.ofDays(7));
                } else if (status == 1) {
                    stringRedisTemplate.opsForValue().set(key, "2", Duration.ofSeconds(LOCK_TTL_SECONDS));
                } else {
                    stringRedisTemplate.delete(key);
                }
            }
        } catch (Exception ex) {
            log.warn("按 DB 恢复 Redis 状态位失败，降级删除预扣 key", ex);
            try {
                stringRedisTemplate.delete(keys);
            } catch (Exception ignored) {
                // 35min TTL + 对账任务兜底
            }
        }
    }

    private void evictCalendarCache(List<TimeSlot> slots) {
        if (slots == null || slots.isEmpty()) {
            return;
        }
        List<String> keys = slots.stream()
                .filter(slot -> slot.getCourtId() != null && slot.getSlotDate() != null)
                .map(slot -> String.format(RedisKeyConstants.SLOT_CALENDAR, slot.getCourtId(), slot.getSlotDate().toString()))
                .distinct()
                .toList();
        if (keys.isEmpty()) {
            return;
        }
        // 第一删：立即删除
        try {
            stringRedisTemplate.delete(keys);
        } catch (Exception e) {
            log.warn("删除时段日历缓存失败 keys={}", keys, e);
        }
        // 第二删：1s 延迟消息，由 CalendarEvictListener 消费执行
        try {
            rocketMQTemplate.syncSendDelayTimeMills(MqConstants.TOPIC_CALENDAR_EVICT, new CalendarEvictMsg(keys), 1000L);
        } catch (Exception e) {
            // 第一删已完成，第二删丢失只影响短暂一致性，可接受
            log.error("发送日历缓存延迟双删消息失败 keys={}", keys, e);
        }
    }
}