package com.campusloop.chat.vo;

/**
 * 会话列表/详情视图。counterpart 是当前用户视角下的另一方。
 */
public record ConversationView(
        String id,
        String itemId,
        String itemTitle,
        String coverUrl,
        CounterpartView counterpart,
        String lastMessage,
        String lastMessageAt,
        long unreadCount
) {

    public record CounterpartView(String id, String nickname) {
    }
}
