package com.fitvenue.venue.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.fitvenue.venue.entity.TimeSlot;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 时段 Mapper
 */
public interface TimeSlotMapper extends BaseMapper<TimeSlot> {

    /**
     * 批量插入时段，命中唯一键 (court_id, slot_date, start_time) 时跳过该行。
     * 用 ON DUPLICATE KEY UPDATE 做无操作更新，而不是 INSERT IGNORE，
     * 避免把非唯一键错误也静默吞掉；返回值只统计真正插入的行。
     */
    @Insert("""
            <script>
            INSERT INTO t_time_slot
                (court_id, venue_id, slot_date, start_time, end_time, price_cents, status, version, created_at, updated_at)
            VALUES
            <foreach collection="list" item="s" separator=",">
                (#{s.courtId}, #{s.venueId}, #{s.slotDate}, #{s.startTime}, #{s.endTime},
                 #{s.priceCents}, #{s.status}, #{s.version}, NOW(), NOW())
            </foreach>
            ON DUPLICATE KEY UPDATE id = t_time_slot.id
            </script>
            """)
    int batchInsertSkipExisting(@Param("list") List<TimeSlot> slots);
}
