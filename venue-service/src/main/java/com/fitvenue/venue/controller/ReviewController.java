package com.fitvenue.venue.controller;

import com.fitvenue.common.result.PageResult;
import com.fitvenue.common.result.Result;
import com.fitvenue.venue.dto.ReviewCreateDTO;
import com.fitvenue.venue.service.ReviewService;
import com.fitvenue.venue.vo.ReviewVO;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 评价接口：场馆评价分页（公开）、发表评价（登录，过滤器已强制 JWT）
 */
@RestController
@RequestMapping("/api/review")
@RequiredArgsConstructor
public class ReviewController {

    private final ReviewService reviewService;

    /** 场馆评价分页 */
    @GetMapping("/venue/{venueId}")
    public Result<PageResult<ReviewVO>> page(@PathVariable("venueId") Long venueId,
                                             @RequestParam(defaultValue = "1") long current,
                                             @RequestParam(defaultValue = "10") long size) {
        return Result.ok(reviewService.pageByVenue(venueId, current, size));
    }

    /** 发表评价：{venueId, orderNo, score, content}，Feign 校验存在已完成订单 */
    @PostMapping
    public Result<Void> create(@Valid @RequestBody ReviewCreateDTO dto) {
        reviewService.create(dto);
        return Result.ok();
    }
}