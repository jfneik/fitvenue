package com.fitvenue.venue.controller;

import com.fitvenue.common.annotation.RequireRole;
import com.fitvenue.common.result.Result;
import com.fitvenue.venue.dto.CourtSaveDTO;
import com.fitvenue.venue.dto.VenueSaveDTO;
import com.fitvenue.venue.service.FileService;
import com.fitvenue.venue.service.VenueService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * 管理端接口：场馆/场地管理、上下架、图片上传（需 ADMIN 角色）
 */
@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
@RequireRole("ADMIN")
public class AdminVenueController {

    private final VenueService venueService;
    private final FileService fileService;

    /** 新增场馆（含 GEOADD、写 ES） */
    @PostMapping("/venue")
    public Result<Long> createVenue(@Valid @RequestBody VenueSaveDTO dto) {
        return Result.ok(venueService.createVenue(dto));
    }

    /** 更新场馆（删缓存、GEO、ES 同步） */
    @PutMapping("/venue/{id}")
    public Result<Void> updateVenue(@PathVariable("id") Long id, @Valid @RequestBody VenueSaveDTO dto) {
        venueService.updateVenue(id, dto);
        return Result.ok();
    }

    /** 上下架：POST /api/admin/venue/{id}/status/{status}（0下架 1上架） */
    @PostMapping("/venue/{id}/status/{status}")
    public Result<Void> changeStatus(@PathVariable("id") Long id, @PathVariable("status") Integer status) {
        venueService.changeStatus(id, status);
        return Result.ok();
    }

    /** 新增场地 */
    @PostMapping("/court")
    public Result<Long> createCourt(@Valid @RequestBody CourtSaveDTO dto) {
        return Result.ok(venueService.createCourt(dto));
    }

    /** 上传场馆图片到 MinIO，返回 URL */
    @PostMapping("/venue/{venueId}/image")
    public Result<String> uploadImage(@PathVariable("venueId") Long venueId,
                                      @RequestParam("file") MultipartFile file) {
        venueService.getVenueDTO(venueId);
        return Result.ok(fileService.upload(venueId, file));
    }
}