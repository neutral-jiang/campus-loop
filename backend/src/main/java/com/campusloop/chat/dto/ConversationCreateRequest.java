package com.campusloop.chat.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/**
 * 按商品发起或复用会话。
 */
public record ConversationCreateRequest(
        @NotNull(message = "商品 ID 不能为空")
        @Positive(message = "商品 ID 必须为正数")
        Long itemId
) {
}
