package com.fitvenue.user.service;

import java.time.LocalDate;
import java.util.function.Predicate;

/**
 * 打卡计算器：纯函数便于单元测试（不依赖 Redis/DB）。
 * 抽出独立类的原因：连续天数规则是纯逻辑，依赖注入只会让它难以测试——
 * 用 Predicate 抽象"某天是否打卡"，Redis BitMap 与内存 Map 都能当作数据源传入。
 */
public final class CheckinCalculator {

    /** 工具类禁止实例化：全部能力以静态方法提供 */
    private CheckinCalculator() {
    }

    /**
     * 从 endDate 起向前数连续打卡天数（可跨月，由调用方的 checker 决定）。
     * 规则：endDate 当天必须已打卡（今天没打则连续数为 0，今天打了从今天往前数）；
     * 遇到第一个未打卡日即停。回溯上限 366 天：防异常数据（位图全 1）导致死循环，
     * 业务上"连续一年"也足够表达。
     *
     * @param endDate   起算日期（今天或所查月的最后一天）
     * @param isChecked 该日期是否已打卡
     * @return 连续打卡天数
     */
    public static int computeStreak(LocalDate endDate, Predicate<LocalDate> isChecked) {
        int streak = 0;
        LocalDate cursor = endDate;
        // 最多回溯一年，防止异常数据导致死循环
        for (int i = 0; i < 366 && isChecked.test(cursor); i++) {
            streak++;
            cursor = cursor.minusDays(1);
        }
        return streak;
    }
}