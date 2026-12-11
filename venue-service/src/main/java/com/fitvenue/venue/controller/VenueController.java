package com.fitvenue.venue.controller;

import com.alibaba.csp.sentinel.annotation.SentinelResource;
import com.alibaba.csp.sentinel.slots.block.BlockException;
import com.fitvenue.common.exception.BusinessException;
import com.fitvenue.common.result.ErrorCode;
import com.fitvenue.common.result.PageResult;
import com.fitvenue.common.result.Result;
import com.fitvenue.venue.service.SearchService;
import com.fitvenue.venue.service.VenueService;
import com.fitvenue.venue.vo.CourtVO;
import com.fitvenue.venue.vo.VenueVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 场馆浏览接口（公开）：分页、热门榜、附近场馆、ES 搜索、详情、场地列表
 */
@Slf4j
@RestController
@RequestMapping("/api/venue")
@RequiredArgsConstructor
public class VenueController {

    private final VenueService venueService;
    private final SearchService searchService;

    /** 分页（DB 查询）：city 精确、keyword 模糊、sportType 关联场地过滤 */
    @GetMapping("/page")
    public Result<PageResult<VenueVO>> page(@RequestParam(defaultValue = "1") long current,
                                            @RequestParam(defaultValue = "10") long size,
                                            @RequestParam(required = false) String city,
                                            @RequestParam(required = false) String keyword,
                                            @RequestParam(required = false) String sportType) {
        return Result.ok(venueService.page(current, size, city, keyword, sportType));
    }

    /** 热门场馆榜：支付成功 ZINCRBY 维护的周热度 ZSet 前 10 */
    @GetMapping("/hot")
    public Result<List<VenueVO>> hot() {
        return Result.ok(venueService.hot());
    }

    /** 附近场馆：GEOSEARCH，距离升序前 20，radiusKm 默认 5 */
    @GetMapping("/nearby")
    public Result<List<VenueVO>> nearby(@RequestParam double lng,
                                        @RequestParam double lat,
                                        @RequestParam(defaultValue = "5") double radiusKm) {
        return Result.ok(venueService.nearby(lng, lat, radiusKm));
    }

    /** ES 全文搜索：keyword 可空，city/tag 可选过滤，name 高亮 */
    @GetMapping("/search")
    public Result<PageResult<VenueVO>> search(@RequestParam(required = false) String keyword,
                                              @RequestParam(required = false) String city,
                                              @RequestParam(required = false) String tag,
                                              @RequestParam(defaultValue = "1") long current,
                                              @RequestParam(defaultValue = "10") long size) {
        return Result.ok(searchService.search(keyword, city, tag, current, size));
    }

    /** 场馆详情：Cache-Aside + 空值缓存 + 随机 TTL + Redisson 锁防击穿；Sentinel 限流保护 */
    @GetMapping("/{id}")
    @SentinelResource(value = "venueDetail", blockHandler = "venueDetailBlock")
    public Result<VenueVO> detail(@PathVariable("id") Long id) {
        VenueVO vo = venueService.getDetail(id);
        if (vo == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND);
        }
        return Result.ok(vo);
    }

    /**
     * Sentinel 限流降级入口（blockHandler）：方法签名 = 原方法参数 + BlockException，供 @SentinelResource 回调。
     * QPS 超过 100 时走到这里，返回明确限流错误码（而非超时/502），保护下游缓存与 DB
     */
    public Result<VenueVO> venueDetailBlock(Long id, BlockException e) {
        log.warn("场馆详情被限流 venueId={}", id);
        return Result.fail(ErrorCode.TOO_MANY_REQUESTS);
    }

    /** 场馆下场地列表 */
    @GetMapping("/{id}/courts")
    public Result<List<CourtVO>> courts(@PathVariable("id") Long id) {
        return Result.ok(venueService.listCourts(id));
    }
}