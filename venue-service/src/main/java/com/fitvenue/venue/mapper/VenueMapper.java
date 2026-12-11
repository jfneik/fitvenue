package com.fitvenue.venue.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.fitvenue.venue.entity.Venue;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

/**
 * 场馆 Mapper
 */
public interface VenueMapper extends BaseMapper<Venue> {

    /**
     * 原子重算场馆均分与评价数：聚合子查询与 UPDATE 在同一条 SQL 内完成，
     * 由 InnoDB 行锁保证"两笔并发评价不会互相覆盖统计快照"（先聚合后覆盖写会丢更新）。
     * MySQL 允许 UPDATE 的子查询引用其他表（t_review），均分保留 1 位小数，无评价时为 0。
     *
     * @return 影响行数（场馆存在恒为 1）
     */
    @Update("UPDATE t_venue SET "
            + "avg_score = (SELECT IFNULL(ROUND(AVG(score), 1), 0) FROM t_review WHERE venue_id = #{venueId}), "
            + "review_count = (SELECT COUNT(*) FROM t_review WHERE venue_id = #{venueId}) "
            + "WHERE id = #{venueId}")
    int recalcScore(@Param("venueId") Long venueId);
}