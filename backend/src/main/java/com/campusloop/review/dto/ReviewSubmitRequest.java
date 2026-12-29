package com.campusloop.review.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * 提交评价请求体。评分 1-5 整数；文字 0-500 字；后端复验资格与唯一性。
 */
public record ReviewSubmitRequest(
        @NotNull(message = "订单 ID 不能为空")
        Long orderId,

        @NotNull(message = "评分不能为空")
        @Min(value = 1, message = "评分须为 1-5 星")
        @Max(value = 5, message = "评分须为 1-5 星")
        Integer rating,

        @Size(max = 500, message = "评价文字不超过 500 字")
        String content
) {
}
