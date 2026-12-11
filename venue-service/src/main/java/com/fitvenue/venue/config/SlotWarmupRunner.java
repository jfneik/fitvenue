package com.fitvenue.venue.config;

import com.fitvenue.venue.service.SlotGenerationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.concurrent.TimeUnit;

/**
 * 启动预热：每次 venue-service 启动时，按"启动当天"补齐未来 14 天的可约时段，
 * 并顺带清理 90 天前的历史时段。
 *
 * <p>解决的问题：XXL-Job 的 slotGenerateJob 只在每天 01:00 执行，且调度过期策略为忽略；
 * 机器停机数天再启动时，窗口内没有时段，用户打开场馆详情就是空的。启动钩子让
 * "启动当天 ~ +14 天"立即有库存，日常滚动仍由每日任务负责。
 *
 * <p>容错：生成失败只告警，绝不阻断服务启动；多实例用 Redisson 锁互斥，
 * Redis 不可用时降级为直接执行（DB 唯一键保证幂等）。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SlotWarmupRunner implements ApplicationRunner {

    /** 与每日任务互斥的启动补齐锁 */
    private static final String WARMUP_LOCK = "slot:warmup:lock";

    private static final long LOCK_LEASE_SECONDS = 180L;

    private final SlotGenerationService slotGenerationService;
    private final RedissonClient redissonClient;

    @Override
    public void run(ApplicationArguments args) {
        long start = System.currentTimeMillis();
        RLock lock = redissonClient.getLock(WARMUP_LOCK);
        boolean locked = false;
        boolean lockAvailable = true;
        try {
            try {
                locked = lock.tryLock(0, LOCK_LEASE_SECONDS, TimeUnit.SECONDS);
            } catch (Exception e) {
                lockAvailable = false;
                log.warn("[启动预热] 获取时段生成锁失败，降级为直接执行: {}", e.getMessage());
            }
            if (lockAvailable && !locked) {
                log.info("[启动预热] 其他实例正在生成时段，本实例跳过");
                return;
            }
            LocalDate today = LocalDate.now();
            int generated = slotGenerationService.generate(
                    today, today.plusDays(SlotGenerationService.WINDOW_DAYS));
            int purged = slotGenerationService.purgeBefore(
                    today.minusDays(SlotGenerationService.RETENTION_DAYS));
            log.info("[启动预热] 完成：新生成时段 {} 条，清理历史 {} 条，耗时 {} ms",
                    generated, purged, System.currentTimeMillis() - start);
        } catch (Exception e) {
            log.warn("[启动预热] 时段初始化失败（不影响服务启动，等待每日任务兜底）", e);
        } finally {
            if (locked) {
                try {
                    lock.unlock();
                } catch (Exception e) {
                    log.warn("[启动预热] 释放时段生成锁失败: {}", e.getMessage());
                }
            }
        }
    }
}
