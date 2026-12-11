package com.fitvenue.venue.job;

import com.fitvenue.venue.service.SlotGenerationService;
import com.xxl.job.core.context.XxlJobHelper;
import com.xxl.job.core.handler.annotation.XxlJob;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.LocalDate;

/**
 * 时段生成任务（每日 01:00）：补齐"今天 ~ 今天+14 天"的整点时段，
 * 并清理 RETENTION_DAYS 天前的历史时段。
 *
 * <p>生成逻辑与启动预热共用 SlotGenerationService：今天只生成当前时间之后的时段，
 * 已存在的 (court_id, slot_date, start_time) 跳过；动态定价规则见 SlotPriceCalculator。
 * 停机期间错过的调度由启动预热补齐，本任务负责连续运行时的窗口滚动。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SlotGenerateJob {

    private final SlotGenerationService slotGenerationService;

    @XxlJob("slotGenerateJob")
    public void slotGenerateJob() {
        LocalDate today = LocalDate.now();
        int generated = slotGenerationService.generate(
                today, today.plusDays(SlotGenerationService.WINDOW_DAYS));
        int purged = slotGenerationService.purgeBefore(
                today.minusDays(SlotGenerationService.RETENTION_DAYS));
        String msg = String.format("slotGenerateJob 执行完成：新生成时段 %d 条，清理历史 %d 条", generated, purged);
        log.info(msg);
        XxlJobHelper.log(msg);
    }
}
