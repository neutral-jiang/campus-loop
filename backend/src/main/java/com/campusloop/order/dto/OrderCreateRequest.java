package com.campusloop.order.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/**
 * 创建订单请求。订单金额由商品域锁单快照决定，不接受客户端金额。
 */
public record OrderCreateRequest(
        @NotNull(message = "商品 ID 不能为空")
        @Positive(message = "商品 ID 必须为正数")
        Long itemId
) {
}
