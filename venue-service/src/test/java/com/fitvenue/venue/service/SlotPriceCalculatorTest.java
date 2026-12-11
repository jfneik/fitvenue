package com.fitvenue.venue.service;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalTime;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 动态定价单测：不依赖 Spring 上下文与任何中间件。
 * 测试日期选取：2026-10-07 为周三（平日），2026-10-10 为周六、2026-10-11 为周日（周末）。
 */
class SlotPriceCalculatorTest {

    /** 平日：2026-10-07 周三 */
    private static final LocalDate WEDNESDAY = LocalDate.of(2026, 10, 7);
    /** 周末：2026-10-10 周六 */
    private static final LocalDate SATURDAY = LocalDate.of(2026, 10, 10);
    /** 周末：2026-10-11 周日 */
    private static final LocalDate SUNDAY = LocalDate.of(2026, 10, 11);

    @Test
    @DisplayName("平日白天：原价 ×1")
    void weekdayOffPeak() {
        assertEquals(10000L, SlotPriceCalculator.calculate(10000L, WEDNESDAY, LocalTime.of(10, 0)));
    }

    @Test
    @DisplayName("平日高峰：开始时间 17:00（含）起 ×1.5")
    void weekdayPeak() {
        assertEquals(15000L, SlotPriceCalculator.calculate(10000L, WEDNESDAY, LocalTime.of(17, 0)));
        assertEquals(15000L, SlotPriceCalculator.calculate(10000L, WEDNESDAY, LocalTime.of(21, 0)));
    }

    @Test
    @DisplayName("平日高峰边界：16:59 与 22:00（不含）均按非高峰计价")
    void weekdayPeakBoundary() {
        assertEquals(10000L, SlotPriceCalculator.calculate(10000L, WEDNESDAY, LocalTime.of(16, 59)));
        assertEquals(10000L, SlotPriceCalculator.calculate(10000L, WEDNESDAY, LocalTime.of(22, 0)));
    }

    @Test
    @DisplayName("周末白天：×1.2（周六/周日均生效）")
    void weekendOffPeak() {
        assertEquals(12000L, SlotPriceCalculator.calculate(10000L, SATURDAY, LocalTime.of(10, 0)));
        assertEquals(12000L, SlotPriceCalculator.calculate(10000L, SUNDAY, LocalTime.of(14, 0)));
    }

    @Test
    @DisplayName("周末高峰：两条规则叠加 ×1.8")
    void weekendPeak() {
        assertEquals(18000L, SlotPriceCalculator.calculate(10000L, SATURDAY, LocalTime.of(18, 0)));
        assertEquals(18000L, SlotPriceCalculator.calculate(10000L, SUNDAY, LocalTime.of(17, 0)));
    }

    @Test
    @DisplayName("最终价格向上取整到元")
    void roundUpToYuan() {
        // 平日白天：123.45 元 → 124 元
        assertEquals(12400L, SlotPriceCalculator.calculate(12345L, WEDNESDAY, LocalTime.of(10, 0)));
        // 平日高峰：123.45 × 1.5 = 185.175 元 → 186 元
        assertEquals(18600L, SlotPriceCalculator.calculate(12345L, WEDNESDAY, LocalTime.of(17, 0)));
        // 周末白天：123.45 × 1.2 = 148.14 元 → 149 元
        assertEquals(14900L, SlotPriceCalculator.calculate(12345L, SATURDAY, LocalTime.of(10, 0)));
        // 周末高峰：123.45 × 1.8 = 222.21 元 → 223 元
        assertEquals(22300L, SlotPriceCalculator.calculate(12345L, SATURDAY, LocalTime.of(18, 0)));
    }
}