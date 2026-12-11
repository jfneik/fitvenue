package com.fitvenue.venue.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fitvenue.api.dto.VenueDTO;
import com.fitvenue.common.constant.RedisKeyConstants;
import com.fitvenue.common.exception.BusinessException;
import com.fitvenue.common.result.ErrorCode;
import com.fitvenue.common.result.PageResult;
import com.fitvenue.common.util.JsonUtils;
import com.fitvenue.venue.dto.CourtSaveDTO;
import com.fitvenue.venue.dto.VenueSaveDTO;
import com.fitvenue.venue.entity.Court;
import com.fitvenue.venue.entity.Venue;
import com.fitvenue.venue.mapper.CourtMapper;
import com.fitvenue.venue.mapper.VenueMapper;
import com.fitvenue.venue.vo.CourtVO;
import com.fitvenue.venue.vo.VenueVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.data.geo.Distance;
import org.springframework.data.geo.GeoResult;
import org.springframework.data.geo.GeoResults;
import org.springframework.data.geo.Point;
import org.springframework.data.redis.connection.RedisGeoCommands;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.domain.geo.GeoReference;
import org.springframework.data.redis.domain.geo.Metrics;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

/**
 * 场馆服务：分页、详情（Cache-Aside + 空值缓存 + 随机 TTL + Redisson 锁防击穿）、热门榜（ZSet）、
 * 附近场馆（Redis GEO）、管理端增改与上下架（GEO + ES 同步）。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class VenueService {

    /** 场馆详情缓存 TTL 基准：30min，±5min 随机抖动（防雪崩） */
    private static final long DETAIL_TTL_BASE_SECONDS = 30 * 60L;
    private static final long DETAIL_TTL_JITTER_SECONDS = 5 * 60L;

    /** 空值缓存 TTL：60s（防穿透） */
    private static final long NULL_TTL_SECONDS = 60L;

    /** 详情重建互斥锁：等待 3s、持有 10s */
    private static final long LOCK_WAIT_SECONDS = 3L;
    private static final long LOCK_LEASE_SECONDS = 10L;

    private final VenueMapper venueMapper;
    private final CourtMapper courtMapper;
    private final StringRedisTemplate stringRedisTemplate;
    private final RedissonClient redissonClient;
    private final SearchService searchService;

    /**
     * 分页查询（DB）：city 精确匹配；keyword 对场馆名/标签/简介模糊匹配；
     * sportType 通过 t_court 关联过滤（查出含该运动类型场地的场馆集合，再 in 过滤场馆）。
     * 注：sportType 也可退化为按场馆名字/标签模糊，此处用场地表关联更精确。
     */
    public PageResult<VenueVO> page(long current, long size, String city, String keyword, String sportType) {
        LambdaQueryWrapper<Venue> wrapper = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(city)) {
            wrapper.eq(Venue::getCity, city);
        }
        if (StringUtils.hasText(keyword)) {
            wrapper.and(w -> w.like(Venue::getName, keyword)
                    .or().like(Venue::getTags, keyword)
                    .or().like(Venue::getIntro, keyword));
        }
        if (StringUtils.hasText(sportType)) {
            List<Long> venueIds = courtMapper.selectList(new LambdaQueryWrapper<Court>()
                            .eq(Court::getSportType, sportType))
                    .stream().map(Court::getVenueId).distinct().toList();
            if (venueIds.isEmpty()) {
                return PageResult.of(Collections.emptyList(), 0L, current, size);
            }
            wrapper.in(Venue::getId, venueIds);
        }
        wrapper.orderByDesc(Venue::getId);
        Page<Venue> page = venueMapper.selectPage(new Page<>(Math.max(current, 1), Math.min(Math.max(size, 1), 100)), wrapper);
        List<VenueVO> list = page.getRecords().stream().map(this::toVO).toList();
        return PageResult.of(list, page.getTotal(), page.getCurrent(), page.getSize());
    }

    /**
     * 场馆详情：Cache-Aside。
     * 1. 命中 venue:info:{id} 直接返回（反序列化失败视为脏缓存，丢弃后走重建，不让坏数据打挂接口）；
     * 2. 命中 venue:null:{id}（60s 空值缓存）视为不存在；
     * 3. 均未命中 → Redisson 锁（venue:info:lock:{id}）互斥重建，双重检查，TTL=30min±5min 随机防雪崩。
     *
     * @return 场馆详情；不存在返回 null（由调用方决定 404）
     */
    public VenueVO getDetail(Long id) {
        String infoKey = String.format(RedisKeyConstants.VENUE_INFO, id);
        String nullKey = String.format(RedisKeyConstants.VENUE_NULL, id);
        // 1. 读详情缓存：命中且反序列化成功直接返回；脏缓存丢弃降级重建
        String json = readCacheQuietly(infoKey);
        VenueVO cachedVo = parseVenueQuietly(json);
        if (cachedVo != null) {
            return cachedVo;
        }
        // 2. 空值缓存命中：该 id 确认不存在，防穿透
        try {
            if (Boolean.TRUE.equals(stringRedisTemplate.hasKey(nullKey))) {
                return null;
            }
        } catch (Exception e) {
            log.warn("读取场馆空值缓存失败 key={}", nullKey, e);
        }
        // 3. 未命中：分布式锁互斥重建（防击穿）
        RLock lock = redissonClient.getLock(String.format(RedisKeyConstants.VENUE_INFO_LOCK, id));
        boolean locked = false;
        try {
            locked = lock.tryLock(LOCK_WAIT_SECONDS, LOCK_LEASE_SECONDS, TimeUnit.SECONDS);
        } catch (Exception e) {
            // Redis 异常：降级为无锁直查 DB
            log.warn("场馆详情重建加锁失败 venueId={}", id, e);
        }
        if (locked) {
            try {
                // 双重检查：等锁期间可能已被其他线程重建或写入空值缓存
                json = readCacheQuietly(infoKey);
                VenueVO doubleCheckVo = parseVenueQuietly(json);
                if (doubleCheckVo != null) {
                    return doubleCheckVo;
                }
                if (hasNullCacheQuietly(nullKey)) {
                    return null;
                }
                Venue venue = venueMapper.selectById(id);
                if (venue == null) {
                    // 空值缓存 60s，防止不存在的 id 反复打穿 DB
                    writeCacheQuietly(nullKey, "", Duration.ofSeconds(NULL_TTL_SECONDS));
                    return null;
                }
                VenueVO vo = toVO(venue);
                long ttl = DETAIL_TTL_BASE_SECONDS
                        + ThreadLocalRandom.current().nextLong(-DETAIL_TTL_JITTER_SECONDS, DETAIL_TTL_JITTER_SECONDS + 1);
                writeCacheQuietly(infoKey, JsonUtils.toJson(vo), Duration.ofSeconds(ttl));
                return vo;
            } finally {
                if (lock.isHeldByCurrentThread()) {
                    try {
                        lock.unlock();
                    } catch (Exception e) {
                        log.warn("释放场馆详情锁失败 venueId={}", id, e);
                    }
                }
            }
        }
        // 4. 未抢到锁：短暂等待后重读缓存（大概率已被重建）；仍未命中则直查 DB 兜底
        try {
            TimeUnit.MILLISECONDS.sleep(100);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        json = readCacheQuietly(infoKey);
        VenueVO fallbackVo = parseVenueQuietly(json);
        if (fallbackVo != null) {
            return fallbackVo;
        }
        Venue venue = venueMapper.selectById(id);
        return venue == null ? null : toVO(venue);
    }

    /**
     * 热门场馆榜：支付成功消息 ZINCRBY 维护的周热度 ZSet，取前 10 并复用详情缓存回填。
     */
    public List<VenueVO> hot() {
        Set<String> ids = stringRedisTemplate.opsForZSet().reverseRange(RedisKeyConstants.VENUE_HOT_WEEK, 0, 9);
        if (ids == null || ids.isEmpty()) {
            return Collections.emptyList();
        }
        // 保持 ZSet 热度降序，逐个回填详情；member 解析失败（脏数据）跳过该条，不让整个榜单 500
        return ids.stream()
                .map(member -> {
                    try {
                        return Long.valueOf(member);
                    } catch (NumberFormatException e) {
                        log.warn("[热门榜] 非法 member 已跳过: {}", member);
                        return null;
                    }
                })
                .filter(Objects::nonNull)
                .map(this::getDetail)
                .filter(vo -> vo != null && Integer.valueOf(1).equals(vo.getStatus()))
                .toList();
    }

    /**
     * 附近场馆：GEOSEARCH 以经纬度为圆心、radiusKm 半径（公里），距离升序取前 20，仅返回上架场馆。
     */
    public List<VenueVO> nearby(double lng, double lat, double radiusKm) {
        if (!Double.isFinite(lng) || lng < -180.0 || lng > 180.0
                || !Double.isFinite(lat) || lat < -85.05112878 || lat > 85.05112878
                || !Double.isFinite(radiusKm) || radiusKm <= 0 || radiusKm > 500.0) {
            throw new BusinessException(ErrorCode.PARAM_ERROR, "经纬度或搜索半径参数非法");
        }
        GeoResults<RedisGeoCommands.GeoLocation<String>> results = stringRedisTemplate.opsForGeo()
                .search(RedisKeyConstants.VENUE_GEO,
                        GeoReference.<String>fromCoordinate(lng, lat),
                        new Distance(radiusKm, Metrics.KILOMETERS),
                        RedisGeoCommands.GeoSearchCommandArgs.newGeoSearchArgs()
                                .limit(20).includeDistance().sortAscending());
        if (results == null) {
            return Collections.emptyList();
        }
        List<VenueVO> list = new ArrayList<>();
        for (GeoResult<RedisGeoCommands.GeoLocation<String>> geoResult : results) {
            String member = geoResult.getContent() == null ? null : geoResult.getContent().getName();
            Long venueId;
            try {
                venueId = Long.valueOf(member);
            } catch (NumberFormatException e) {
                log.warn("[附近场馆] 非法 GEO member 已跳过: {}", member);
                continue;
            }
            VenueVO vo = getDetail(venueId);
            if (vo == null || !Integer.valueOf(1).equals(vo.getStatus())) {
                continue;
            }
            Distance distance = geoResult.getDistance();
            if (distance != null) {
                vo.setDistanceKm(BigDecimal.valueOf(distance.getValue())
                        .setScale(2, RoundingMode.HALF_UP).doubleValue());
            }
            list.add(vo);
        }
        return list;
    }

    /**
     * 管理端-新增场馆：落库后在事务提交时同步 GEO 与 ES
     */
    @Transactional(rollbackFor = Exception.class)
    public Long createVenue(VenueSaveDTO dto) {
        Venue venue = new Venue();
        applySaveDTO(venue, dto);
        venue.setStatus(1);
        venue.setAvgScore(BigDecimal.ZERO);
        venue.setReviewCount(0);
        venueMapper.insert(venue);
        runAfterCommit(() -> {
            geoAddQuietly(venue);
            searchService.saveDoc(venue);
        });
        log.info("管理员新增场馆 id={}, name={}", venue.getId(), venue.getName());
        return venue.getId();
    }

    /**
     * 管理端-更新场馆：事务提交后同步 GEO/ES 并删除缓存
     */
    @Transactional(rollbackFor = Exception.class)
    public void updateVenue(Long id, VenueSaveDTO dto) {
        Venue venue = venueMapper.selectById(id);
        if (venue == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND);
        }
        applySaveDTO(venue, dto);
        venueMapper.updateById(venue);
        runAfterCommit(() -> {
            geoAddQuietly(venue);
            searchService.saveDoc(venue);
            evictVenueCache(id);
        });
        log.info("管理员更新场馆 id={}, name={}", id, venue.getName());
    }

    /**
     * 管理端-上下架：事务提交后同步 ES 并删详情缓存
     */
    @Transactional(rollbackFor = Exception.class)
    public void changeStatus(Long id, Integer status) {
        if (status == null || (status != 0 && status != 1)) {
            throw new BusinessException(ErrorCode.PARAM_ERROR, "status 仅支持 0(下架)/1(上架)");
        }
        Venue venue = venueMapper.selectById(id);
        if (venue == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND);
        }
        venueMapper.update(null, new LambdaUpdateWrapper<Venue>()
                .eq(Venue::getId, id)
                .set(Venue::getStatus, status)
                .set(Venue::getUpdatedAt, LocalDateTime.now()));
        venue.setStatus(status);
        runAfterCommit(() -> {
            searchService.saveDoc(venue);
            evictVenueCache(id);
        });
        log.info("管理员变更场馆状态 id={}, status={}", id, status);
    }

    /**
     * 管理端-新增场地
     */
    @Transactional(rollbackFor = Exception.class)
    public Long createCourt(CourtSaveDTO dto) {
        Venue venue = venueMapper.selectById(dto.getVenueId());
        if (venue == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "场馆不存在");
        }
        Court court = new Court();
        court.setVenueId(dto.getVenueId());
        court.setName(dto.getName());
        court.setSportType(dto.getSportType());
        court.setStatus(1);
        courtMapper.insert(court);
        log.info("管理员新增场地 id={}, venueId={}, name={}", court.getId(), court.getVenueId(), court.getName());
        return court.getId();
    }

    /**
     * 场馆下场地列表（含停用，前端置灰展示）
     */
    public List<CourtVO> listCourts(Long venueId) {
        return courtMapper.selectList(new LambdaQueryWrapper<Court>()
                        .eq(Court::getVenueId, venueId)
                        .orderByAsc(Court::getId))
                .stream().map(this::toVO).toList();
    }

    /**
     * 内部接口：场馆详情 DTO（订单侧展示与校验用）
     */
    public VenueDTO getVenueDTO(Long id) {
        Venue venue = venueMapper.selectById(id);
        if (venue == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "场馆不存在");
        }
        VenueDTO dto = new VenueDTO();
        dto.setId(venue.getId());
        dto.setName(venue.getName());
        dto.setCity(venue.getCity());
        dto.setDistrict(venue.getDistrict());
        dto.setAddress(venue.getAddress());
        dto.setLng(venue.getLng());
        dto.setLat(venue.getLat());
        dto.setCover(venue.getCover());
        dto.setIntro(venue.getIntro());
        dto.setTags(splitTags(venue.getTags()));
        dto.setOpenTime(venue.getOpenTime());
        dto.setCloseTime(venue.getCloseTime());
        dto.setBasePriceCents(venue.getBasePriceCents());
        dto.setAvgScore(venue.getAvgScore());
        dto.setStatus(venue.getStatus());
        return dto;
    }

    /**
     * 场馆详情缓存失效：删除详情缓存与空值缓存（更新/上下架/评价后调用）
     */
    public void evictVenueCache(Long venueId) {
        try {
            stringRedisTemplate.delete(List.of(
                    String.format(RedisKeyConstants.VENUE_INFO, venueId),
                    String.format(RedisKeyConstants.VENUE_NULL, venueId)));
        } catch (Exception e) {
            log.warn("删除场馆缓存失败 venueId={}", venueId, e);
        }
    }

    /**
     * 将保存请求的业务字段复制到实体（新增与更新共用；不含 status/均分/评价数等受控字段）
     */
    private void applySaveDTO(Venue venue, VenueSaveDTO dto) {
        venue.setName(dto.getName());
        venue.setCity(dto.getCity());
        venue.setDistrict(dto.getDistrict());
        venue.setAddress(dto.getAddress());
        venue.setLng(dto.getLng());
        venue.setLat(dto.getLat());
        venue.setCover(dto.getCover());
        venue.setIntro(dto.getIntro());
        if (dto.getTags() == null) {
            venue.setTags(null);
        } else {
            String joined = dto.getTags().stream()
                    .filter(Objects::nonNull)
                    .map(String::trim)
                    .filter(s -> !s.isEmpty())
                    .collect(Collectors.joining(","));
            venue.setTags(joined.isEmpty() ? null : joined);
        }
        venue.setOpenTime(dto.getOpenTime());
        venue.setCloseTime(dto.getCloseTime());
        venue.setBasePriceCents(dto.getBasePriceCents());
    }

    /** GEO 写入（member=venueId）：失败仅告警，不影响主流程 */
    private void geoAddQuietly(Venue venue) {
        if (venue.getLng() == null || venue.getLat() == null) {
            return;
        }
        try {
            stringRedisTemplate.opsForGeo().add(RedisKeyConstants.VENUE_GEO,
                    new Point(venue.getLng().doubleValue(), venue.getLat().doubleValue()),
                    String.valueOf(venue.getId()));
        } catch (Exception e) {
            log.warn("GEO 写入失败 venueId={}", venue.getId(), e);
        }
    }

    /**
     * 读缓存失败仅告警并按 miss 处理（返回 null）：Redis 抖动不应放大为接口 5xx，降级直查 DB
     */
    private boolean hasNullCacheQuietly(String nullKey) {
        try {
            return Boolean.TRUE.equals(stringRedisTemplate.hasKey(nullKey));
        } catch (Exception e) {
            log.warn("读取场馆空值缓存失败 key={}", nullKey, e);
            return false;
        }
    }

    private void runAfterCommit(Runnable action) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    action.run();
                }
            });
        } else {
            action.run();
        }
    }

    private String readCacheQuietly(String key) {
        try {
            return stringRedisTemplate.opsForValue().get(key);
        } catch (Exception e) {
            log.warn("读取场馆缓存失败 key={}", key, e);
            return null;
        }
    }

    /**
     * 反序列化详情缓存：入参 null（缓存 miss）直接返回 null；
     * JSON 损坏（截断/结构变更）时记告警并返回 null，调用方降级查库重建——
     * 脏缓存只应造成一次回源，不应演变为 TTL 窗口内持续 500。
     */
    private VenueVO parseVenueQuietly(String json) {
        if (json == null) {
            return null;
        }
        try {
            return JsonUtils.parse(json, VenueVO.class);
        } catch (Exception e) {
            log.warn("场馆详情缓存反序列化失败，降级查库重建", e);
            return null;
        }
    }

    /**
     * 写缓存失败仅告警：Cache-Aside 回填失败不影响本次返回，
     * 下次请求重新回源（缓存只是加速层，DB 才是事实来源）。
     */
    private void writeCacheQuietly(String key, String value, Duration ttl) {
        try {
            stringRedisTemplate.opsForValue().set(key, value, ttl);
        } catch (Exception e) {
            log.warn("写入场馆缓存失败 key={}", key, e);
        }
    }

    /**
     * Venue 实体 → 列表/详情 VO：tags 拆分为列表，供前端直接渲染
     */
    private VenueVO toVO(Venue venue) {
        VenueVO vo = new VenueVO();
        vo.setId(venue.getId());
        vo.setName(venue.getName());
        vo.setCity(venue.getCity());
        vo.setDistrict(venue.getDistrict());
        vo.setAddress(venue.getAddress());
        vo.setLng(venue.getLng());
        vo.setLat(venue.getLat());
        vo.setCover(venue.getCover());
        vo.setIntro(venue.getIntro());
        vo.setTags(splitTags(venue.getTags()));
        vo.setOpenTime(venue.getOpenTime());
        vo.setCloseTime(venue.getCloseTime());
        vo.setBasePriceCents(venue.getBasePriceCents());
        vo.setAvgScore(venue.getAvgScore());
        vo.setReviewCount(venue.getReviewCount());
        vo.setStatus(venue.getStatus());
        return vo;
    }

    /**
     * Court 实体 → 场地 VO
     */
    private CourtVO toVO(Court court) {
        CourtVO vo = new CourtVO();
        vo.setId(court.getId());
        vo.setVenueId(court.getVenueId());
        vo.setName(court.getName());
        vo.setSportType(court.getSportType());
        vo.setStatus(court.getStatus());
        return vo;
    }

    /**
     * 逗号分隔标签字符串 → 去空白、去空项的列表（库中为 null/空白时返回空列表，避免前端判空）
     */
    private List<String> splitTags(String tags) {
        if (!StringUtils.hasText(tags)) {
            return Collections.emptyList();
        }
        return Arrays.stream(tags.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .collect(Collectors.toList());
    }
}