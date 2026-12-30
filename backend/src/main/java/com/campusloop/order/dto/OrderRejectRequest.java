package com.campusloop.order.dto;

import jakarta.validation.constraints.Size;

/**
 * 商家拒绝订单请求；拒绝原因可空。
 */
public record OrderRejectRequest(
        @Size(max = 255, message = "拒绝原因不能超过 255 个字符")
        String rejectReason
) {
}
