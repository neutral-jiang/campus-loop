package com.campusloop.chat.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 发送站内消息；内容为 1-1000 字的纯文本。
 */
public record MessageCreateRequest(
        @NotBlank(message = "消息内容不能为空")
        @Size(max = 1000, message = "消息内容不能超过 1000 字")
        String content
) {
}
