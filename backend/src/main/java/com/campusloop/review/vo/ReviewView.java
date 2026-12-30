package com.campusloop.review.vo;

import com.campusloop.common.util.TimeUtils;
import com.campusloop.review.entity.Review;

/**
 * 评价视图。ID 为字符串避免 JS 精度问题；时间统一格式化。
 */
public record ReviewView(
        String id,
        String orderId,
        String itemId,
        String reviewerId,
        String sellerId,
        Integer rating,
        String content,
        String buyerNickname,
        String createdAt) {

    public static ReviewView from(Review review, String buyerNickname) {
        return new ReviewView(
                String.valueOf(review.getId()),
                String.valueOf(review.getOrderId()),
                String.valueOf(review.getItemId()),
                String.valueOf(review.getReviewerId()),
                String.valueOf(review.getSellerId()),
                review.getRating(),
                review.getContent() == null ? "" : review.getContent(),
                buyerNickname,
                TimeUtils.format(review.getCreatedAt()));
    }
}
