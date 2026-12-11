package com.fitvenue.user.service;

import com.fitvenue.common.constant.RedisKeyConstants;
import com.fitvenue.common.exception.BusinessException;
import com.fitvenue.common.result.ErrorCode;
import com.fitvenue.user.entity.UserCheckin;
import com.fitvenue.user.mapper.UserCheckinMapper;
import com.fitvenue.user.vo.CheckinCalendarVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * 运动打卡服务：Redis BitMap 记录（key=checkin:{userId}:{yyyyMM}，offset=日-1），MySQL 留痕兜底。
 * 为什么用 BitMap：一个用户一个月只占约 31 bit（约 4 字节），全年打卡的存储成本极低，
 * 天然支持"当天是否打卡 / 当月打卡日历 / 连续天数"三类高频读。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CheckinService {

    /** BitMap key 的月份段格式：yyyyMM */
    private static final DateTimeFormatter YM = DateTimeFormatter.ofPattern("yyyyMM");

    private final StringRedisTemplate redisTemplate;
    private final UserCheckinMapper checkinMapper;

    /**
     * 每日打卡：SETBIT 置位 + MySQL 落库双写。
     * 先 GETBIT 预检（快速失败省一次 DB 往返），再"先落库、后置位"：
     * 为什么先落库后置位——DB 的 (user_id, checkin_date) 唯一键是并发裁决点，
     * 两个并发请求只有一个 insert 成功，天然防止重复打卡；若反过来先置位，
     * DB 插入失败还要回退 Redis 位（回退本身也有竞态）。置位失败时补偿删 DB 记录，保证两边一致。
     */
    public void checkin(Long userId) {
        LocalDate today = LocalDate.now();
        String key = String.format(RedisKeyConstants.CHECKIN_BITMAP, userId, today.format(YM));
        // offset = 日-1：1 号占 bit 0，31 号占 bit 30，一个月最多 31 bit
        int offset = today.getDayOfMonth() - 1;
        if (Boolean.TRUE.equals(redisTemplate.opsForValue().getBit(key, offset))) {
            throw new BusinessException(ErrorCode.CHECKIN_DUPLICATE);
        }
        // 先落库（唯一键裁决并发），成功后再置位；置位失败则回滚 DB 记录，保证两边一致
        UserCheckin record = new UserCheckin();
        record.setUserId(userId);
        record.setCheckinDate(today);
        try {
            checkinMapper.insert(record);
        } catch (DuplicateKeyException e) {
            // 并发或冷 Redis 场景下补写一次打卡位，保证日历视图与库一致
            try {
                redisTemplate.opsForValue().setBit(key, offset, true);
            } catch (Exception ignored) {
                // 补位失败不覆盖已打卡提示
            }
            throw new BusinessException(ErrorCode.CHECKIN_DUPLICATE);
        }
        try {
            redisTemplate.opsForValue().setBit(key, offset, true);
        } catch (Exception e) {
            // 补偿：Redis 不可用时回滚刚插入的 DB 记录，用户重试即可，不留"库有位无"的脏数据
            checkinMapper.deleteById(record.getId());
            log.error("打卡 Redis 置位失败，已回滚 DB 记录 userId={}", userId, e);
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "打卡失败，请重试");
        }
        log.info("用户打卡成功 userId={} date={}", userId, today);
    }

    /**
     * 打卡日历：当月打卡日列表 + 当月累计 + 截至今天的连续天数（可跨月）。
     * 逐位读取当月 BitMap（约 31 次 GETBIT，本地耗时可忽略；量大时可改 executePipelined 批量读）。
     * 连续天数的截止日取 min(所查月末, 今天)：查历史月 = 该月末日，查当月/未来月 = 今天，
     * 配合 getBit 按月换 key，实现跨月连续统计。
     */
    public CheckinCalendarVO calendar(Long userId, String month) {
        // 参数防御：非法月份格式返回明确的参数错误（400 语义），而不是让 DateTimeParseException 冒泡成 500
        YearMonth yearMonth;
        try {
            yearMonth = YearMonth.parse(month);
        } catch (Exception e) {
            throw new BusinessException(ErrorCode.PARAM_ERROR, "月份格式应为 yyyy-MM，如 2026-10");
        }
        int daysInMonth = yearMonth.lengthOfMonth();

        // 逐位读取当月 BitMap（约 31 次 GETBIT，本地耗时可忽略；量大时可用 executePipelined 或位域一次性读取优化）
        List<Integer> days = new ArrayList<>();
        for (int day = 1; day <= daysInMonth; day++) {
            if (getBit(userId, yearMonth.atDay(day))) {
                days.add(day);
            }
        }

        // 连续天数：截至今天（未来月份/历史月份取月末），可跨月
        LocalDate today = LocalDate.now();
        LocalDate endDate = yearMonth.atEndOfMonth();
        if (today.isBefore(endDate)) {
            endDate = today;
        }
        int streak = CheckinCalculator.computeStreak(endDate, day -> getBit(userId, day));

        CheckinCalendarVO vo = new CheckinCalendarVO();
        vo.setMonth(month);
        vo.setDays(days);
        vo.setTotalDays(days.size());
        vo.setStreakDays(streak);
        return vo;
    }

    /**
     * 读取某天打卡位：按日期所属月份拼 BitMap key，offset=日-1，未打卡/键不存在均视为 false
     */
    private boolean getBit(Long userId, LocalDate date) {
        String key = String.format(RedisKeyConstants.CHECKIN_BITMAP, userId, date.format(YM));
        return Boolean.TRUE.equals(redisTemplate.opsForValue().getBit(key, date.getDayOfMonth() - 1));
    }
}