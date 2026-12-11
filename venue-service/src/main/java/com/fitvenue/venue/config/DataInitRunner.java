package com.fitvenue.venue.config;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fitvenue.common.constant.RedisKeyConstants;
import com.fitvenue.venue.entity.Venue;
import com.fitvenue.venue.mapper.VenueMapper;
import com.fitvenue.venue.service.SearchService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.data.geo.Point;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 启动预热：
 * 1. ES 索引引导——VenueDoc 不随启动自动建索引，首次启动（或 ES 晚于本服务就绪）时主动重建，
 *    避免首日管理端新增场馆时 saveDoc 静默失败、搜索不到；
 * 2. GEO 数据预热——演示库里预置的场馆经纬度写入 Redis GEO，保证"附近场馆"开箱可用。
 * 两步都允许失败（ES/Redis 未就绪），由 esSyncJob / 后续请求自愈。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DataInitRunner implements ApplicationRunner {

    private final SearchService searchService;
    private final VenueMapper venueMapper;
    private final StringRedisTemplate redisTemplate;

    /**
     * 启动后执行：先重建 ES 索引（否则首条 saveDoc 静默失败），再把带经纬度的场馆写入 GEO。
     * 两步分别 try/catch——中间件未就绪只降级为"晚点有数据"，绝不阻断应用启动
     */
    @Override
    public void run(ApplicationArguments args) {
        try {
            searchService.rebuildAll();
            log.info("[预热] ES 索引重建完成");
        } catch (Exception e) {
            log.warn("[预热] ES 索引重建失败（ES 可能未就绪），esSyncJob 会定时重试: {}", e.getMessage());
        }
        try {
            List<Venue> venues = venueMapper.selectList(new LambdaQueryWrapper<Venue>()
                    .isNotNull(Venue::getLng)
                    .isNotNull(Venue::getLat));
            for (Venue venue : venues) {
                redisTemplate.opsForGeo().add(RedisKeyConstants.VENUE_GEO,
                        new Point(venue.getLng().doubleValue(), venue.getLat().doubleValue()),
                        String.valueOf(venue.getId()));
            }
            log.info("[预热] GEO 数据写入完成 count={}", venues.size());
        } catch (Exception e) {
            log.warn("[预热] GEO 数据写入失败（Redis 可能未就绪），场馆更新时会重新写入: {}", e.getMessage());
        }
    }
}