package com.fitvenue.venue.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;

/**
 * 时段动态定价计算器（纯静态方法、无状态，便于单元测试）。
 * 定价规则：
 * 1. 周末（周六/周日）：单价 × 1.2
 * 2. 高峰时段（开始时间落在 [17:00, 22:00) 区间）：单价 × 1.5
 * 3. 两条规则可叠加：周末高峰即 × 1.8
 * 4. 最终价格向上取整到元（内部以分计价，1 元 = 100 分）
 */
public final class SlotPriceCalculator {

    /** 周末上浮倍率 */
    private static final BigDecimal WEEKEND_RATE = new BigDecimal("1.2");

    /** 高峰上浮倍率 */
    private static final BigDecimal PEAK_RATE = new BigDecimal("1.5");

    /** 高峰开始时间（含） */
    private static final LocalTime PEAK_START = LocalTime.of(17, 0);

    /** 高峰结束时间（不含） */
    private static final LocalTime PEAK_END = LocalTime.of(22, 0);

    private SlotPriceCalculator() {
    }

    /**
     * 计算某时段的最终单价（分），向上取整到元
     *
     * @param basePriceCents 基础价（分），即场馆 base_price_cents（每小时）
     * @param slotDate       时段日期（判断周末：周六/周日）
     * @param startTime      时段开始时间（按开始时间是否落入 [17:00, 22:00) 判断高峰）
     * @return 最终价格（分），已向上取整到整元
     */
    public static long calculate(Long basePriceCents, LocalDate slotDate, LocalTime startTime) {
        if (basePriceCents == null || basePriceCents < 0 || slotDate == null || startTime == null) {
            throw new IllegalArgumentException("Invalid slot price arguments");
        }
        BigDecimal price = BigDecimal.valueOf(basePriceCents);
        DayOfWeek dayOfWeek = slotDate.getDayOfWeek();
        boolean weekend = dayOfWeek == DayOfWeek.SATURDAY || dayOfWeek == DayOfWeek.SUNDAY;
        // 高峰判定：开始时间 >= 17:00 且 < 22:00
        boolean peak = !startTime.isBefore(PEAK_START) && startTime.isBefore(PEAK_END);
        if (weekend) {
            price = price.multiply(WEEKEND_RATE);
        }
        if (peak) {
            price = price.multiply(PEAK_RATE);
        }
        // 向上取整到元：分 → 元（CEILING）→ 再换回分
        return price.divide(BigDecimal.valueOf(100), 0, RoundingMode.CEILING)
                .multiply(BigDecimal.valueOf(100))
                .longValueExact();
    }
}