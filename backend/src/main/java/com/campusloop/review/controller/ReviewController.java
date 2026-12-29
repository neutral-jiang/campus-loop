package com.campusloop.review.controller;

import com.campusloop.common.api.ApiResponse;
import com.campusloop.common.api.PageResult;
import com.campusloop.review.dto.ReviewSubmitRequest;
import com.campusloop.review.service.ReviewService;
import com.campusloop.review.vo.RatingSummary;
import com.campusloop.review.vo.ReviewView;
import com.campusloop.security.CurrentUser;
import com.campusloop.security.LoginUser;
import com.campusloop.security.PublicEndpoint;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "评价与信誉", description = "买家对已完成订单评价、商品/商家评价列表与信誉汇总（B 域 #7）")
@RestController
@RequestMapping("/api/v1/reviews")
public class ReviewController {

    private final ReviewService reviewService;

    public ReviewController(ReviewService reviewService) {
        this.reviewService = reviewService;
    }

    @Operation(summary = "买家：提交本人已完成订单的评价（一单一评）")
    @PostMapping
    public ApiResponse<ReviewView> submit(@CurrentUser LoginUser user,
                                          @Valid @RequestBody ReviewSubmitRequest request) {
        return ApiResponse.ok(reviewService.submitReview(user.id(), request));
    }

    @PublicEndpoint
    @Operation(summary = "公开：按商品分页列出评价（最新在前）")
    @GetMapping("/items/{itemId}")
    public ApiResponse<PageResult<ReviewView>> listByItem(@PathVariable Long itemId,
                                                           @RequestParam(required = false) Integer page,
                                                           @RequestParam(required = false) Integer pageSize) {
        return ApiResponse.ok(reviewService.listByItem(itemId, page, pageSize));
    }

    @PublicEndpoint
    @Operation(summary = "公开：按商家分页列出评价（最新在前）")
    @GetMapping("/sellers/{sellerId}")
    public ApiResponse<PageResult<ReviewView>> listBySeller(@PathVariable Long sellerId,
                                                             @RequestParam(required = false) Integer page,
                                                             @RequestParam(required = false) Integer pageSize) {
        return ApiResponse.ok(reviewService.listBySeller(sellerId, page, pageSize));
    }

    @PublicEndpoint
    @Operation(summary = "公开：商家信誉汇总（平均分 1 位小数 + 评价数）")
    @GetMapping("/sellers/{sellerId}/summary")
    public ApiResponse<RatingSummary> summary(@PathVariable Long sellerId) {
        return ApiResponse.ok(reviewService.summaryBySeller(sellerId));
    }
}
