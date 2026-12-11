package com.fitvenue.user.service;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 连续打卡计算单元测试（纯函数，不依赖任何中间件）
 */
class CheckinCalculatorTest {

    @Test
    @DisplayName("连续三天：今天与前两天都打卡，连续 3 天")
    void shouldCountThreeConsecutiveDays() {
        LocalDate today = LocalDate.of(2026, 10, 5);
        int streak = CheckinCalculator.computeStreak(today,
                d -> !d.isBefore(today.minusDays(2)));
        assertEquals(3, streak);
    }

    @Test
    @DisplayName("中间断一天，连续数只算到断点")
    void shouldStopAtGap() {
        LocalDate today = LocalDate.of(2026, 10, 5);
        // 今天和昨天打卡，前天没打
        int streak = CheckinCalculator.computeStreak(today,
                d -> d.equals(today) || d.equals(today.minusDays(1)));
        assertEquals(2, streak);
    }

    @Test
    @DisplayName("从未打卡：起始日未打卡，连续数为 0")
    void shouldReturnZeroWhenNeverCheckedIn() {
        LocalDate today = LocalDate.of(2026, 10, 5);
        int streak = CheckinCalculator.computeStreak(today, d -> false);
        assertEquals(0, streak);
    }

    @Test
    @DisplayName("可跨月连续：月末月初衔接（9/30、10/1、10/2）")
    void shouldSpanAcrossMonths() {
        LocalDate today = LocalDate.of(2026, 10, 2);
        // 9 月 30、10 月 1、10 月 2 连续
        int streak = CheckinCalculator.computeStreak(today,
                d -> !d.isBefore(LocalDate.of(2026, 9, 30)));
        assertEquals(3, streak);
    }
}