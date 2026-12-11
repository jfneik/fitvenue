package com.fitvenue.venue.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fitvenue.api.feign.OrderClient;
import com.fitvenue.common.context.UserContext;
import com.fitvenue.common.exception.BusinessException;
import com.fitvenue.common.result.ErrorCode;
import com.fitvenue.common.result.PageResult;
import com.fitvenue.common.util.JsonUtils;
import com.fitvenue.venue.dto.ReviewCreateDTO;
import com.fitvenue.venue.entity.Review;
import com.fitvenue.venue.entity.Venue;
import com.fitvenue.venue.mapper.ReviewMapper;
import com.fitvenue.venue.mapper.VenueMapper;
import com.fitvenue.venue.vo.ReviewVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.List;

/**
 * 评价服务：已完成订单才能评价（Feign 校验订单侧），一单一评（唯一键兜底），
 * 评价后重算场馆均分/评价数并失效场馆详情缓存与同步 ES。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ReviewService {

    private final ReviewMapper reviewMapper;
    private final VenueMapper venueMapper;
    private final OrderClient orderClient;
    private final VenueService venueService;
    private final SearchService searchService;

    /**
     * 发表评价：Feign 精校验（订单存在、归属当前用户、已核销完成、属于该场馆）→ 插入评价（唯一键冲突即重复评价）→ 重算均分 → 删场馆缓存
     */
    @Transactional(rollbackFor = Exception.class)
    public void create(ReviewCreateDTO dto) {
        Long userId = UserContext.getUserId();
        if (userId == null) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED);
        }
        // Feign 校验评价资格（订单侧接口，降级即 fail-fast 抛异常）；orderNo 归属校验防冒用他人订单号
        Boolean allowed = JsonUtils.getData(orderClient.reviewAllowed(userId, dto.getVenueId(), dto.getOrderNo()));
        if (!Boolean.TRUE.equals(allowed)) {
            throw new BusinessException(ErrorCode.REVIEW_NOT_ALLOWED);
        }
        Review review = new Review();
        review.setVenueId(dto.getVenueId());
        review.setUserId(userId);
        review.setOrderNo(dto.getOrderNo());
        review.setScore(dto.getScore());
        review.setContent(dto.getContent());
        try {
            reviewMapper.insert(review);
        } catch (DuplicateKeyException e) {
            // 唯一键 uk_order_no 兜底：一单只能评一次
            throw new BusinessException(ErrorCode.REVIEW_DUPLICATED);
        }
        recalcVenueScore(dto.getVenueId());
        Long venueId = dto.getVenueId();
        Runnable afterCommit = () -> {
            venueService.evictVenueCache(venueId);
            Venue updated = venueMapper.selectById(venueId);
            if (updated != null) {
                searchService.saveDoc(updated);
            }
        };
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    afterCommit.run();
                }
            });
        } else {
            afterCommit.run();
        }
        log.info("评价成功 userId={}, venueId={}, orderNo={}, score={}",
                userId, dto.getVenueId(), dto.getOrderNo(), dto.getScore());
    }

    /**
     * 场馆评价分页：按该场馆筛选、id 倒序（最新在前）
     */
    public PageResult<ReviewVO> pageByVenue(Long venueId, long current, long size) {
        long safeCurrent = Math.max(current, 1);
        long safeSize = Math.min(Math.max(size, 1), 100);
        Page<Review> page = reviewMapper.selectPage(new Page<>(safeCurrent, safeSize),
                new LambdaQueryWrapper<Review>()
                        .eq(Review::getVenueId, venueId)
                        .orderByDesc(Review::getId));
        List<ReviewVO> list = page.getRecords().stream().map(this::toVO).toList();
        return PageResult.of(list, page.getTotal(), page.getCurrent(), page.getSize());
    }

    /**
     * 重算 t_venue.avg_score / review_count：AVG(score) + COUNT(*)，均分保留 1 位小数。
     * 用 VenueMapper.recalcScore 的单条原子 SQL（聚合子查询内联 UPDATE）：
     * 原"先聚合后覆盖写"在两笔并发评价时会互相覆盖统计快照（丢更新），单语句由 InnoDB 行锁保证原子。
     */
    private void recalcVenueScore(Long venueId) {
        venueMapper.recalcScore(venueId);
    }

    /**
     * Review 实体 → 评价 VO（含创建时间，前端展示用）
     */
    private ReviewVO toVO(Review review) {
        ReviewVO vo = new ReviewVO();
        vo.setId(review.getId());
        vo.setVenueId(review.getVenueId());
        vo.setUserId(review.getUserId());
        vo.setOrderNo(review.getOrderNo());
        vo.setScore(review.getScore());
        vo.setContent(review.getContent());
        vo.setCreatedAt(review.getCreatedAt());
        return vo;
    }
}