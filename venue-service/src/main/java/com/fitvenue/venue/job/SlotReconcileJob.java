package com.fitvenue.venue.job;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.fitvenue.common.constant.RedisKeyConstants;
import com.fitvenue.venue.entity.TimeSlot;
import com.fitvenue.venue.mapper.TimeSlotMapper;
import com.xxl.job.core.context.XxlJobHelper;
import com.xxl.job.core.handler.annotation.XxlJob;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 时段对账任务（兜底自愈，每 30 分钟）：
 * 1. DB status=1(锁定) 但 lock_order_no 为空 → 复位为 0（可约）；
 * 2. DB 超过 25 小时仍处于锁定态（覆盖最长 24h 拼场招募期）的僵尸行 → 复位 DB、Redis 与日历缓存；
 * 3. 今天 status=0 的时段，若 Redis 状态位仍为 "2"（孤儿锁）→ 复核 DB 后重置为 "1"。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SlotReconcileJob {

    /** 僵尸锁阈值：覆盖最长 24 小时拼场招募期 + 1 小时缓冲，避免误伤招募中的拼场单 */
    private static final long ZOMBIE_LOCK_HOURS = 25L;

    private final TimeSlotMapper timeSlotMapper;
    private final StringRedisTemplate stringRedisTemplate;

    @XxlJob("slotReconcileJob")
    public void slotReconcileJob() {
        LocalDateTime now = LocalDateTime.now();
        // 1. 修复 DB：锁定态但无归属订单号
        int dbFixed = timeSlotMapper.update(null, new LambdaUpdateWrapper<TimeSlot>()
                .eq(TimeSlot::getStatus, 1)
                .isNull(TimeSlot::getLockOrderNo)
                .set(TimeSlot::getStatus, 0)
                .set(TimeSlot::getUpdatedAt, now));

        // 2. 兜底清理僵尸锁定（超过 25 小时仍处于 status=1，避免误伤最长 24h 的招募中拼场单）
        LocalDateTime zombieThreshold = now.minusHours(ZOMBIE_LOCK_HOURS);
        List<TimeSlot> zombieSlots = timeSlotMapper.selectList(new LambdaQueryWrapper<TimeSlot>()
                .eq(TimeSlot::getStatus, 1)
                .isNotNull(TimeSlot::getLockOrderNo)
                .lt(TimeSlot::getUpdatedAt, zombieThreshold)
                .last("LIMIT 500"));
        int zombie = 0;
        if (!zombieSlots.isEmpty()) {
            List<Long> zombieIds = zombieSlots.stream().map(TimeSlot::getId).toList();
            zombie = timeSlotMapper.update(null, new LambdaUpdateWrapper<TimeSlot>()
                    .in(TimeSlot::getId, zombieIds)
                    .eq(TimeSlot::getStatus, 1)
                    .lt(TimeSlot::getUpdatedAt, zombieThreshold)
                    .set(TimeSlot::getStatus, 0)
                    .set(TimeSlot::getLockOrderNo, null)
                    .set(TimeSlot::getUpdatedAt, now));
            if (zombie > 0) {
                for (TimeSlot slot : zombieSlots) {
                    try {
                        stringRedisTemplate.opsForValue().set(
                                String.format(RedisKeyConstants.SLOT_STATUS, slot.getId()), "1", Duration.ofHours(2));
                    } catch (Exception e) {
                        log.warn("僵尸锁复位 Redis 失败 slotId={}", slot.getId(), e);
                    }
                }
                List<String> calKeys = zombieSlots.stream()
                        .filter(s -> s.getCourtId() != null && s.getSlotDate() != null)
                        .map(s -> String.format(RedisKeyConstants.SLOT_CALENDAR, s.getCourtId(), s.getSlotDate()))
                        .distinct()
                        .toList();
                if (!calKeys.isEmpty()) {
                    try {
                        stringRedisTemplate.delete(calKeys);
                    } catch (Exception e) {
                        log.warn("僵尸锁清理日历缓存失败 keys={}", calKeys, e);
                    }
                }
                log.warn("slotReconcileJob 复位僵尸锁定 {} 条（release 失败残留）", zombie);
            }
        }

        // 3. 清理今天 Redis 孤儿锁：DB 已可约但 Redis 位仍为 "2"（写前复核 DB，避免误伤并发新锁单）
        int redisFixed = 0;
        LocalDateTime quietThreshold = now.minusMinutes(1);
        List<TimeSlot> todaySlots = timeSlotMapper.selectList(new LambdaQueryWrapper<TimeSlot>()
                .eq(TimeSlot::getSlotDate, LocalDate.now())
                .eq(TimeSlot::getStatus, 0));
        for (TimeSlot slot : todaySlots) {
            if (slot.getUpdatedAt() != null && !slot.getUpdatedAt().isBefore(quietThreshold)) {
                continue;
            }
            String key = String.format(RedisKeyConstants.SLOT_STATUS, slot.getId());
            try {
                String value = stringRedisTemplate.opsForValue().get(key);
                if ("2".equals(value)) {
                    TimeSlot latest = timeSlotMapper.selectById(slot.getId());
                    if (latest != null && Integer.valueOf(0).equals(latest.getStatus())) {
                        stringRedisTemplate.opsForValue().set(key, "1", Duration.ofHours(2));
                        redisFixed++;
                    }
                }
            } catch (Exception e) {
                log.warn("时段对账处理 Redis 失败 slotId={}", slot.getId(), e);
            }
        }
        log.info("slotReconcileJob 执行完成：DB 复位 {} 条，僵尸锁复位 {} 条，Redis 孤儿锁清理 {} 条", dbFixed, zombie, redisFixed);
        XxlJobHelper.log("slotReconcileJob 执行完成：DB 复位 {} 条，僵尸锁复位 {} 条，Redis 孤儿锁清理 {} 条", dbFixed, zombie, redisFixed);
    }
}