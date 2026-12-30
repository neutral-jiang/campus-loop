package com.campusloop.review.controller;

import com.campusloop.common.api.ApiResponse;
import com.campusloop.review.dto.ReviewSubmitRequest;
import com.campusloop.review.service.ReviewService;
import com.campusloop.review.vo.ReviewableOrderView;
import com.campusloop.review.vo.ReviewView;
import com.campusloop.security.CurrentUser;
import com.campusloop.security.LoginUser;
import com.campusloop.security.RequireRole;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "评价与信誉", description = "买家对已完成订单评价、商品/商家评价列表与信誉汇总（B 域 #7）")
@RestController
@RequestMapping("/api/v1/reviews")
public class ReviewController {

    private final ReviewService reviewService;

    public ReviewController(ReviewService reviewService) {
        this.reviewService = reviewService;
    }

    @RequireRole("USER")
    @Operation(summary = "买家：提交本人已完成订单的评价（一单一评）")
    @PostMapping
    public ApiResponse<ReviewView> submit(@CurrentUser LoginUser user,
                                          @Valid @RequestBody ReviewSubmitRequest request) {
        return ApiResponse.ok(reviewService.submitReview(user.id(), request));
    }

    @RequireRole("USER")
    @Operation(summary = "买家：本人已完成订单及评价状态")
    @GetMapping("/reviewable-orders")
    public ApiResponse<List<ReviewableOrderView>> reviewableOrders(@CurrentUser LoginUser user) {
        return ApiResponse.ok(reviewService.listReviewableOrders(user.id()));
    }

}
