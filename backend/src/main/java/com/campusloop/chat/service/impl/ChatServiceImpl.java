package com.campusloop.chat.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.campusloop.chat.dto.ConversationCreateRequest;
import com.campusloop.chat.dto.MessageCreateRequest;
import com.campusloop.chat.entity.Conversation;
import com.campusloop.chat.entity.Message;
import com.campusloop.chat.mapper.ConversationMapper;
import com.campusloop.chat.mapper.MessageMapper;
import com.campusloop.chat.service.ChatService;
import com.campusloop.chat.vo.ConversationView;
import com.campusloop.chat.vo.MessageView;
import com.campusloop.chat.vo.UnreadCountView;
import com.campusloop.common.api.PageQuery;
import com.campusloop.common.api.PageResult;
import com.campusloop.common.exception.BusinessException;
import com.campusloop.common.util.TimeUtils;
import com.campusloop.item.api.ItemBrief;
import com.campusloop.item.api.ItemQueryService;
import com.campusloop.user.service.UserQueryService;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Objects;

/**
 * C 域站内信：只读 A 域用户摘要和 B 域商品摘要，会话/消息只写 C 域自己的表。
 */
@Service
@Transactional(readOnly = true)
public class ChatServiceImpl implements ChatService {

    private static final String USER = "USER";
    private static final String MERCHANT = "MERCHANT";
    private static final String ON_SALE = "ON_SALE";
    private static final int MESSAGE_MAX_LENGTH = 1000;
    private static final int LAST_MESSAGE_MAX_LENGTH = 500;

    private final ConversationMapper conversationMapper;
    private final MessageMapper messageMapper;
    private final ItemQueryService itemQueryService;
    private final UserQueryService userQueryService;

    public ChatServiceImpl(ConversationMapper conversationMapper,
                           MessageMapper messageMapper,
                           ItemQueryService itemQueryService,
                           UserQueryService userQueryService) {
        this.conversationMapper = conversationMapper;
        this.messageMapper = messageMapper;
        this.itemQueryService = itemQueryService;
        this.userQueryService = userQueryService;
    }

    @Override
    // 唯一键冲突后的重查需要看到并发胜出事务；否则 MySQL 默认 RR 的一致性读快照会继续返回空。
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ConversationView createConversation(Long userId, String role,
                                               ConversationCreateRequest request) {
        requireLoggedIn(userId);
        requireRole(role, USER, "仅普通用户可以发起会话");
        if (request == null || request.itemId() == null) {
            throw BusinessException.badRequest("商品 ID 不能为空");
        }

        Conversation existing = findConversation(request.itemId(), userId);
        if (existing != null) {
            return toView(existing, userId);
        }

        ItemBrief item = itemQueryService.getBrief(request.itemId());
        if (item == null) {
            throw BusinessException.notFound("商品不存在");
        }
        if (userId.equals(item.sellerId())) {
            throw BusinessException.forbidden("不能与自己发起会话");
        }
        if (!ON_SALE.equals(item.status())) {
            throw BusinessException.conflict("商品当前不可发起新会话");
        }

        LocalDateTime now = TimeUtils.now();
        Conversation conversation = new Conversation();
        conversation.setItemId(item.id());
        conversation.setBuyerId(userId);
        conversation.setSellerId(item.sellerId());
        conversation.setCreatedAt(now);
        conversation.setUpdatedAt(now);
        try {
            conversationMapper.insert(conversation);
        } catch (DuplicateKeyException race) {
            // 并发进入同一商品时由 uk_conversation_item_buyer 兜底，再读取胜出的那一行。
            Conversation raced = findConversation(request.itemId(), userId);
            if (raced == null) {
                throw race;
            }
            return toView(raced, userId);
        }
        return toView(conversation, userId);
    }

    @Override
    public PageResult<ConversationView> listConversations(Long userId, String role,
                                                           Integer page, Integer pageSize) {
        requireLoggedIn(userId);
        requireChatRole(role);
        PageQuery query = PageQuery.of(page, pageSize);

        QueryWrapper<Conversation> wrapper = new QueryWrapper<>();
        wrapper.and(w -> w.eq("buyer_id", userId).or().eq("seller_id", userId));
        // 无消息的新会话没有 last_message_at，按创建时间兜底，避免沉到最后。
        wrapper.orderByDesc("COALESCE(last_message_at, created_at)").orderByDesc("id");
        Page<Conversation> result = conversationMapper.selectPage(
                new Page<>(query.page(), query.pageSize()), wrapper);
        return PageResult.of(result.getRecords().stream()
                        .map(conversation -> toView(conversation, userId)).toList(),
                result.getTotal(), query.page(), query.pageSize());
    }

    @Override
    public ConversationView getConversation(Long userId, String role, Long conversationId) {
        requireLoggedIn(userId);
        requireChatRole(role);
        Conversation conversation = requireConversation(conversationId);
        requireParticipant(conversation, userId);
        return toView(conversation, userId);
    }

    @Override
    public PageResult<MessageView> listMessages(Long userId, String role, Long conversationId,
                                                Integer page, Integer pageSize) {
        requireLoggedIn(userId);
        requireChatRole(role);
        Conversation conversation = requireConversation(conversationId);
        requireParticipant(conversation, userId);
        PageQuery query = PageQuery.of(page, pageSize);

        Page<Message> result = messageMapper.selectPage(
                new Page<>(query.page(), query.pageSize()),
                new LambdaQueryWrapper<Message>()
                        .eq(Message::getConversationId, conversationId)
                        .orderByDesc(Message::getCreatedAt)
                        .orderByDesc(Message::getId));
        return PageResult.of(result.getRecords().stream().map(this::toView).toList(),
                result.getTotal(), query.page(), query.pageSize());
    }

    @Override
    @Transactional
    public MessageView sendMessage(Long userId, String role, Long conversationId,
                                   MessageCreateRequest request) {
        requireLoggedIn(userId);
        requireChatRole(role);
        Conversation conversation = requireConversation(conversationId);
        requireParticipant(conversation, userId);

        String content = normalizeContent(request == null ? null : request.content());
        Long receiverId = userId.equals(conversation.getBuyerId())
                ? conversation.getSellerId() : conversation.getBuyerId();
        LocalDateTime now = TimeUtils.now();

        Message message = new Message();
        message.setConversationId(conversationId);
        message.setSenderId(userId);
        message.setReceiverId(receiverId);
        message.setContent(content);
        message.setIsRead(0);
        message.setCreatedAt(now);
        messageMapper.insert(message);

        conversationMapper.update(null, new LambdaUpdateWrapper<Conversation>()
                .eq(Conversation::getId, conversationId)
                .set(Conversation::getLastMessage, abbreviate(content, LAST_MESSAGE_MAX_LENGTH))
                .set(Conversation::getLastMessageAt, now)
                .set(Conversation::getUpdatedAt, now));
        return toView(message);
    }

    @Override
    @Transactional
    public UnreadCountView markRead(Long userId, String role, Long conversationId) {
        requireLoggedIn(userId);
        requireChatRole(role);
        Conversation conversation = requireConversation(conversationId);
        requireParticipant(conversation, userId);

        messageMapper.update(null, new LambdaUpdateWrapper<Message>()
                .eq(Message::getConversationId, conversationId)
                .eq(Message::getReceiverId, userId)
                .eq(Message::getIsRead, 0)
                .set(Message::getIsRead, 1));
        return new UnreadCountView(0);
    }

    private Conversation findConversation(Long itemId, Long buyerId) {
        return conversationMapper.selectOne(new LambdaQueryWrapper<Conversation>()
                .eq(Conversation::getItemId, itemId)
                .eq(Conversation::getBuyerId, buyerId));
    }

    private Conversation requireConversation(Long conversationId) {
        if (conversationId == null) {
            throw BusinessException.badRequest("会话 ID 不能为空");
        }
        Conversation conversation = conversationMapper.selectById(conversationId);
        if (conversation == null) {
            throw BusinessException.notFound("会话不存在");
        }
        return conversation;
    }

    private void requireParticipant(Conversation conversation, Long userId) {
        if (!Objects.equals(conversation.getBuyerId(), userId)
                && !Objects.equals(conversation.getSellerId(), userId)) {
            throw BusinessException.forbidden("无权访问该会话");
        }
    }

    private String normalizeContent(String content) {
        if (content == null) {
            throw BusinessException.badRequest("消息内容不能为空");
        }
        String normalized = content.trim();
        if (normalized.isEmpty()) {
            throw BusinessException.badRequest("消息内容不能为空");
        }
        if (normalized.length() > MESSAGE_MAX_LENGTH) {
            throw BusinessException.badRequest("消息内容不能超过 1000 字");
        }
        return normalized;
    }

    private ConversationView toView(Conversation conversation, Long currentUserId) {
        Long counterpartId = Objects.equals(conversation.getBuyerId(), currentUserId)
                ? conversation.getSellerId() : conversation.getBuyerId();
        UserQueryService.UserBrief counterpart = userQueryService.getBrief(counterpartId);
        ItemBrief item = itemQueryService.getBrief(conversation.getItemId());
        long unreadCount = 0;
        if (currentUserId != null) {
            Long count = messageMapper.selectCount(new LambdaQueryWrapper<Message>()
                    .eq(Message::getConversationId, conversation.getId())
                    .eq(Message::getReceiverId, currentUserId)
                    .eq(Message::getIsRead, 0));
            unreadCount = count == null ? 0 : count;
        }
        return new ConversationView(
                String.valueOf(conversation.getId()),
                conversation.getItemId() == null ? null : String.valueOf(conversation.getItemId()),
                item == null ? null : item.title(),
                item == null ? null : item.coverUrl(),
                new ConversationView.CounterpartView(
                        counterpart == null ? null : String.valueOf(counterpart.id()),
                        counterpart == null ? null : counterpart.nickname()),
                conversation.getLastMessage(),
                TimeUtils.format(conversation.getLastMessageAt()),
                unreadCount);
    }

    private MessageView toView(Message message) {
        return new MessageView(
                String.valueOf(message.getId()),
                String.valueOf(message.getConversationId()),
                String.valueOf(message.getSenderId()),
                String.valueOf(message.getReceiverId()),
                message.getContent(),
                Integer.valueOf(1).equals(message.getIsRead()),
                TimeUtils.format(message.getCreatedAt()));
    }

    private void requireLoggedIn(Long userId) {
        if (userId == null) {
            throw BusinessException.unauthorized("请先登录");
        }
    }

    private void requireRole(String role, String expected, String message) {
        if (!expected.equals(role)) {
            throw BusinessException.forbidden(message);
        }
    }

    private void requireChatRole(String role) {
        if (!USER.equals(role) && !MERCHANT.equals(role)) {
            throw BusinessException.forbidden("无权访问站内信");
        }
    }

    private String abbreviate(String content, int maxLength) {
        if (content.length() <= maxLength) {
            return content;
        }
        return content.substring(0, maxLength);
    }
}
