package com.campusloop.analytics.controller;

import com.campusloop.analytics.service.AnalyticsService;
import com.campusloop.analytics.vo.AnalyticsOverviewView;
import com.campusloop.common.api.ApiResponse;
import com.campusloop.security.RequireRole;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@Tag(name = "管理端-运营统计", description = "交易总量、热门类别、会费收入与碳减排估算")
@RequireRole("ADMIN")
@RestController
@RequestMapping("/api/v1/admin/analytics")
public class AdminAnalyticsController {

    private final AnalyticsService analyticsService;

    public AdminAnalyticsController(AnalyticsService analyticsService) {
        this.analyticsService = analyticsService;
    }

    @Operation(summary = "运营统计总览", description = "日期范围包含起止两天，默认最近 30 天。metricsAvailable=false 表示订单域/商品域尚未提供跨域指标实现。")
    @GetMapping("/overview")
    public ApiResponse<AnalyticsOverviewView> overview(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return ApiResponse.ok(analyticsService.overview(from, to));
    }
}
