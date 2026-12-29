package com.campusloop.content.controller;

import com.campusloop.common.api.ApiResponse;
import com.campusloop.common.api.PageResult;
import com.campusloop.content.dto.AnnouncementDtos.AnnouncementDetailVO;
import com.campusloop.content.dto.AnnouncementDtos.AnnouncementSaveReq;
import com.campusloop.content.dto.AnnouncementDtos.AnnouncementSummaryVO;
import com.campusloop.content.service.AnnouncementService;
import com.campusloop.security.CurrentUser;
import com.campusloop.security.LoginUser;
import com.campusloop.security.PublicEndpoint;
import com.campusloop.security.RequireRole;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "公告", description = "公开公告/新闻查询，以及管理端公告管理")
@RestController
@RequestMapping("/api/v1")
public class AnnouncementController {

    private final AnnouncementService announcementService;

    public AnnouncementController(AnnouncementService announcementService) {
        this.announcementService = announcementService;
    }

    @PublicEndpoint
    @Operation(summary = "公开公告列表（仅已发布）")
    @GetMapping("/announcements")
    public ApiResponse<PageResult<AnnouncementSummaryVO>> publicList(
            @RequestParam(required = false) String type,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer pageSize) {
        return ApiResponse.ok(announcementService.pagePublished(type, page, pageSize));
    }

    @PublicEndpoint
    @Operation(summary = "公开公告详情（仅已发布）")
    @GetMapping("/announcements/{id}")
    public ApiResponse<AnnouncementDetailVO> publicDetail(@PathVariable Long id) {
        return ApiResponse.ok(announcementService.getPublished(id));
    }

    @RequireRole("ADMIN")
    @Operation(summary = "管理端公告列表")
    @GetMapping("/admin/announcements")
    public ApiResponse<PageResult<AnnouncementDetailVO>> adminList(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer pageSize) {
        return ApiResponse.ok(announcementService.pageAdmin(status, page, pageSize));
    }

    @RequireRole("ADMIN")
    @Operation(summary = "创建公告草稿")
    @PostMapping("/admin/announcements")
    public ApiResponse<AnnouncementDetailVO> create(@CurrentUser LoginUser user,
                                                     @Valid @RequestBody AnnouncementSaveReq request) {
        return ApiResponse.ok(announcementService.create(request, user.id()));
    }

    @RequireRole("ADMIN")
    @Operation(summary = "编辑公告内容（不改发布状态）")
    @PutMapping("/admin/announcements/{id}")
    public ApiResponse<AnnouncementDetailVO> update(@PathVariable Long id,
                                                     @Valid @RequestBody AnnouncementSaveReq request) {
        return ApiResponse.ok(announcementService.update(id, request));
    }

    @RequireRole("ADMIN")
    @Operation(summary = "发布公告")
    @PostMapping("/admin/announcements/{id}/publish")
    public ApiResponse<AnnouncementDetailVO> publish(@PathVariable Long id) {
        return ApiResponse.ok(announcementService.publish(id));
    }

    @RequireRole("ADMIN")
    @Operation(summary = "下架公告")
    @PostMapping("/admin/announcements/{id}/unpublish")
    public ApiResponse<AnnouncementDetailVO> unpublish(@PathVariable Long id) {
        return ApiResponse.ok(announcementService.unpublish(id));
    }
}
