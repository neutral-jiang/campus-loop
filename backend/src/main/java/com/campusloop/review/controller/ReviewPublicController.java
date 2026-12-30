package com.campusloop.review.controller;

import com.campusloop.common.api.ApiResponse;
import com.campusloop.common.api.PageResult;
import com.campusloop.review.service.ReviewService;
import com.campusloop.review.vo.ReputationView;
import com.campusloop.review.vo.ReviewView;
import com.campusloop.security.PublicEndpoint;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "评价与信誉", description = "公开读取商品/商家评价与商家信誉（B 域 #7）")
@RestController
@RequestMapping("/api/v1")
public class ReviewPublicController {

    private final ReviewService reviewService;

    public ReviewPublicController(ReviewService reviewService) {
        this.reviewService = reviewService;
    }

    @PublicEndpoint
    @Operation(summary = "公开：按商品分页列出评价（最新在前）")
    @GetMapping("/items/{itemId}/reviews")
    public ApiResponse<PageResult<ReviewView>> listByItem(@PathVariable Long itemId,
                                                           @RequestParam(required = false) Integer page,
                                                           @RequestParam(required = false) Integer pageSize) {
        return ApiResponse.ok(reviewService.listByItem(itemId, page, pageSize));
    }

    @PublicEndpoint
    @Operation(summary = "公开：按商家分页列出评价（最新在前）")
    @GetMapping("/merchants/{sellerId}/reviews")
    public ApiResponse<PageResult<ReviewView>> listBySeller(@PathVariable Long sellerId,
                                                             @RequestParam(required = false) Integer page,
                                                             @RequestParam(required = false) Integer pageSize) {
        return ApiResponse.ok(reviewService.listBySeller(sellerId, page, pageSize));
    }

    @PublicEndpoint
    @Operation(summary = "公开：商家信誉汇总（平均分 1 位小数 + 评价数）")
    @GetMapping("/merchants/{sellerId}/reputation")
    public ApiResponse<ReputationView> reputation(@PathVariable Long sellerId) {
        return ApiResponse.ok(reviewService.summaryBySeller(sellerId));
    }
}
