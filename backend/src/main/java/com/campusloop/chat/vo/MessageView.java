package com.campusloop.chat.vo;

/**
 * 消息视图；isRead 由接收者读状态决定。
 */
public record MessageView(
        String id,
        String conversationId,
        String senderId,
        String receiverId,
        String content,
        boolean isRead,
        String createdAt
) {
}
