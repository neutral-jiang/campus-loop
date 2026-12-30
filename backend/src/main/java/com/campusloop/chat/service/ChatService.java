package com.campusloop.chat.service;

import com.campusloop.chat.dto.ConversationCreateRequest;
import com.campusloop.chat.dto.MessageCreateRequest;
import com.campusloop.chat.vo.ConversationView;
import com.campusloop.chat.vo.MessageView;
import com.campusloop.chat.vo.UnreadCountView;
import com.campusloop.common.api.PageResult;

/**
 * C 域站内信服务：会话创建/复用、列表、消息收发、已读。
 */
public interface ChatService {

    ConversationView createConversation(Long userId, String role, ConversationCreateRequest request);

    PageResult<ConversationView> listConversations(Long userId, String role, Integer page, Integer pageSize);

    ConversationView getConversation(Long userId, String role, Long conversationId);

    PageResult<MessageView> listMessages(Long userId, String role, Long conversationId,
                                         Integer page, Integer pageSize);

    MessageView sendMessage(Long userId, String role, Long conversationId, MessageCreateRequest request);

    UnreadCountView markRead(Long userId, String role, Long conversationId);
}
