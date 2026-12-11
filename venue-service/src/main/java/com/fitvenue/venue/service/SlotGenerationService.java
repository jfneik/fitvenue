package com.fitvenue.venue.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.fitvenue.venue.entity.Court;
import com.fitvenue.venue.entity.TimeSlot;
import com.fitvenue.venue.entity.Venue;
import com.fitvenue.venue.mapper.CourtMapper;
import com.fitvenue.venue.mapper.TimeSlotMapper;
import com.fitvenue.venue.mapper.VenueMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 时段生成与历史清理：启动预热（SlotWarmupRunner）与每日任务（SlotGenerateJob）共用。
 *
 * <p>生成规则：场馆营业时间内每小时一段，末段不足一小时不生成；价格用 SlotPriceCalculator
 * 动态定价（周末 ×1.2、高峰 17:00-22:00 ×1.5，可叠加，向上取整到元）。
 * 今天只生成"当前时间之后"的时段，避免产生可约的过去时间。
 *
 * <p>幂等：DB 唯一键 uk_court_date_time 兜底；生成前先查区间内已存在的
 * (court_id, slot_date, start_time)，只批量插入缺失行，日常任务不会重复写 2 万行。
 *
 * <p>清理：只删除 RETENTION_DAYS 天前的历史行，锁定中（status=1）的行留给对账任务处理；
 * 订单明细 t_order_item 已保存日期/时间/价格快照，删除历史时段不影响订单展示。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SlotGenerationService {

    /** 可约窗口：今天起 14 天（前端最多选到 +13，留一天余量） */
    public static final int WINDOW_DAYS = 14;

    /** 历史时段保留天数：覆盖退款、评价、对账窗口 */
    public static final int RETENTION_DAYS = 90;

    /** 单次清理上限，避免启动或任务执行过久 */
    private static final int MAX_PURGE_PER_RUN = 5000;

    /** 单条 DELETE 的最大行数 */
    private static final int PURGE_BATCH_SIZE = 500;

    private final CourtMapper courtMapper;
    private final VenueMapper venueMapper;
    private final TimeSlotMapper timeSlotMapper;

    /**
     * 生成 [from, to] 区间内所有启用场地的整点时段。
     *
     * @param from 起始日期（早于今天会被收敛到今天）
     * @param to   结束日期（含）
     * @return 实际新插入的时段数（已存在的行不计入）
     */
    public int generate(LocalDate from, LocalDate to) {
        LocalDate today = LocalDate.now();
        if (from == null || to == null || from.isAfter(to)) {
            return 0;
        }
        if (from.isBefore(today)) {
            from = today;
        }
        if (to.isBefore(today)) {
            return 0;
        }
        List<Court> courts = courtMapper.selectList(new LambdaQueryWrapper<Court>()
                .eq(Court::getStatus, 1));
        if (courts.isEmpty()) {
            return 0;
        }
        Map<Long, Venue> venueMap = venueMapper.selectBatchIds(
                        courts.stream().map(Court::getVenueId).distinct().toList())
                .stream()
                .collect(Collectors.toMap(Venue::getId, Function.identity()));
        // 一次查出区间内已有 (court, date, start)，按场地分组，避免逐场地回查
        Map<Long, Set<String>> existingKeys = loadExistingKeys(from, to);
        LocalTime now = LocalTime.now();
        int inserted = 0;
        for (Court court : courts) {
            Venue venue = venueMap.get(court.getVenueId());
            if (!isGeneratable(venue)) {
                continue;
            }
            Set<String> courtKeys = existingKeys.getOrDefault(court.getId(), Set.of());
            List<TimeSlot> batch = new ArrayList<>();
            for (LocalDate date = from; !date.isAfter(to); date = date.plusDays(1)) {
                LocalTime cursor = venue.getOpenTime();
                // 每小时一段；LocalTime.plusHours 到 24:00 会回绕到 00:00，
                // 因此必须同时判断 end 未回绕且不超过 close_time，否则营业到 23:00 会死循环
                while (cursor.isBefore(venue.getCloseTime())) {
                    LocalTime end = cursor.plusHours(1);
                    if (end.isBefore(cursor) || end.isAfter(venue.getCloseTime())) {
                        break; // 已回绕或末段不足一小时
                    }
                    boolean alreadyStartedToday = date.isEqual(today) && !cursor.isAfter(now);
                    if (!alreadyStartedToday && !courtKeys.contains(key(date, cursor))) {
                        TimeSlot slot = new TimeSlot();
                        slot.setCourtId(court.getId());
                        slot.setVenueId(court.getVenueId());
                        slot.setSlotDate(date);
                        slot.setStartTime(cursor);
                        slot.setEndTime(end);
                        slot.setPriceCents(SlotPriceCalculator.calculate(
                                venue.getBasePriceCents(), date, cursor));
                        slot.setStatus(0);
                        slot.setVersion(0);
                        batch.add(slot);
                    }
                    cursor = end;
                }
            }
            if (!batch.isEmpty()) {
                inserted += timeSlotMapper.batchInsertSkipExisting(batch);
            }
        }
        log.info("[时段生成] 区间 {} ~ {}：启用场地 {} 个，新插入 {} 条", from, to, courts.size(), inserted);
        return inserted;
    }

    /**
     * 清理 cutoff 之前的历史时段。
     * 按 venue_id + slot_date 分批删除，能走 idx_venue_date；直接按 slot_date 删会全表扫描。
     * 排除 status=1（锁定中）的行，避免误删在途订单占用的时段。
     *
     * @return 实际删除条数（单次最多 MAX_PURGE_PER_RUN 条）
     */
    public int purgeBefore(LocalDate cutoff) {
        if (cutoff == null) {
            return 0;
        }
        List<Object> venueIds = timeSlotMapper.selectObjs(
                new QueryWrapper<TimeSlot>().select("DISTINCT venue_id"));
        int total = 0;
        for (Object idObj : venueIds) {
            if (total >= MAX_PURGE_PER_RUN) {
                break;
            }
            Long venueId = ((Number) idObj).longValue();
            int deleted;
            do {
                deleted = timeSlotMapper.delete(new LambdaQueryWrapper<TimeSlot>()
                        .eq(TimeSlot::getVenueId, venueId)
                        .lt(TimeSlot::getSlotDate, cutoff)
                        .ne(TimeSlot::getStatus, 1)
                        .last("LIMIT " + PURGE_BATCH_SIZE));
                total += deleted;
            } while (deleted == PURGE_BATCH_SIZE && total < MAX_PURGE_PER_RUN);
        }
        if (total > 0) {
            log.info("[时段清理] 删除 {} 之前的历史时段 {} 条", cutoff, total);
        }
        return total;
    }

    /**
     * 查询区间内已存在的时段键：courtId -> {"yyyy-MM-dd|HH:mm"}
     */
    private Map<Long, Set<String>> loadExistingKeys(LocalDate from, LocalDate to) {
        List<TimeSlot> existing = timeSlotMapper.selectList(new LambdaQueryWrapper<TimeSlot>()
                .select(TimeSlot::getCourtId, TimeSlot::getSlotDate, TimeSlot::getStartTime)
                .between(TimeSlot::getSlotDate, from, to));
        Map<Long, Set<String>> map = new HashMap<>();
        for (TimeSlot slot : existing) {
            map.computeIfAbsent(slot.getCourtId(), k -> new HashSet<>())
                    .add(key(slot.getSlotDate(), slot.getStartTime()));
        }
        return map;
    }

    /**
     * 已存在键：日期 + 整点开始时间。LocalTime.toString() 对整点统一为 HH:mm，避免秒位差异。
     */
    private String key(LocalDate date, LocalTime startTime) {
        return date + "|" + startTime;
    }

    /**
     * 场馆是否满足生成条件：上架、营业时间合法（不支持跨天）、基础价存在
     */
    private boolean isGeneratable(Venue venue) {
        return venue != null
                && venue.getStatus() != null && venue.getStatus() == 1
                && venue.getOpenTime() != null && venue.getCloseTime() != null
                && venue.getBasePriceCents() != null
                && venue.getCloseTime().isAfter(venue.getOpenTime());
    }
}
