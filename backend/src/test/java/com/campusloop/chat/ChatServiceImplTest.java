package com.campusloop.chat;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.campusloop.chat.dto.ConversationCreateRequest;
import com.campusloop.chat.dto.MessageCreateRequest;
import com.campusloop.chat.entity.Conversation;
import com.campusloop.chat.entity.Message;
import com.campusloop.chat.mapper.ConversationMapper;
import com.campusloop.chat.mapper.MessageMapper;
import com.campusloop.chat.service.impl.ChatServiceImpl;
import com.campusloop.chat.vo.ConversationView;
import com.campusloop.chat.vo.MessageView;
import com.campusloop.common.exception.BusinessException;
import com.campusloop.item.api.ItemBrief;
import com.campusloop.item.api.ItemQueryService;
import com.campusloop.user.service.UserQueryService;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ChatServiceImplTest {

    private final ConversationMapper conversationMapper = mock(ConversationMapper.class);
    private final MessageMapper messageMapper = mock(MessageMapper.class);
    private final ItemQueryService itemQueryService = mock(ItemQueryService.class);
    private final UserQueryService userQueryService = mock(UserQueryService.class);
    private final ChatServiceImpl service = new ChatServiceImpl(
            conversationMapper, messageMapper, itemQueryService, userQueryService);

    @BeforeAll
    static void initLambdaMetadata() {
        TableInfoHelper.initTableInfo(
                new MapperBuilderAssistant(new MybatisConfiguration(), ""), Conversation.class);
        TableInfoHelper.initTableInfo(
                new MapperBuilderAssistant(new MybatisConfiguration(), ""), Message.class);
    }

    @Test
    void createReusesExistingConversationEvenWhenItemIsNoLongerOnSale() {
        Conversation existing = conversation(7L, 1L, 10L, 20L);
        when(conversationMapper.selectOne(any())).thenReturn(existing);
        when(itemQueryService.getBrief(1L)).thenReturn(item(1L, 20L, "OFF_SHELF"));
        when(userQueryService.getBrief(20L)).thenReturn(
                new UserQueryService.UserBrief(20L, "seller", "会话商家", "MERCHANT", "ACTIVE"));
        when(messageMapper.selectCount(any())).thenReturn(0L);

        ConversationView view = service.createConversation(
                10L, "USER", new ConversationCreateRequest(1L));

        assertEquals("7", view.id());
        assertEquals("1", view.itemId());
        assertEquals("会话商家", view.counterpart().nickname());
        verify(conversationMapper, never()).insert(any(Conversation.class));
    }

    @Test
    void createRejectsNewConversationForOffShelfItem() {
        when(conversationMapper.selectOne(any())).thenReturn(null);
        when(itemQueryService.getBrief(2L)).thenReturn(item(2L, 20L, "OFF_SHELF"));

        BusinessException error = assertThrows(BusinessException.class,
                () -> service.createConversation(10L, "USER", new ConversationCreateRequest(2L)));

        assertEquals(409, error.getCode());
        verify(conversationMapper, never()).insert(any(Conversation.class));
    }

    @Test
    void sendMessageTrimsContentAndStoresUnreadForCounterpart() {
        Conversation conversation = conversation(5L, 1L, 10L, 20L);
        when(conversationMapper.selectById(5L)).thenReturn(conversation);
        doAnswer(invocation -> {
            Message message = invocation.getArgument(0);
            message.setId(99L);
            return 1;
        }).when(messageMapper).insert(any(Message.class));
        when(conversationMapper.update(any(), any())).thenReturn(1);

        MessageView view = service.sendMessage(10L, "USER", 5L, new MessageCreateRequest("  hello  "));

        ArgumentCaptor<Message> captor = ArgumentCaptor.forClass(Message.class);
        verify(messageMapper).insert(captor.capture());
        Message stored = captor.getValue();
        assertEquals("hello", stored.getContent());
        assertEquals(10L, stored.getSenderId());
        assertEquals(20L, stored.getReceiverId());
        assertEquals(0, stored.getIsRead());
        assertEquals("99", view.id());
        assertEquals("hello", view.content());
        assertEquals(false, view.isRead());
    }

    @Test
    void nonParticipantCannotSendMessage() {
        when(conversationMapper.selectById(5L)).thenReturn(conversation(5L, 1L, 10L, 20L));

        BusinessException error = assertThrows(BusinessException.class,
                () -> service.sendMessage(99L, "USER", 5L, new MessageCreateRequest("hello")));

        assertEquals(403, error.getCode());
        verify(messageMapper, never()).insert(any(Message.class));
    }

    private Conversation conversation(Long id, Long itemId, Long buyerId, Long sellerId) {
        Conversation conversation = new Conversation();
        conversation.setId(id);
        conversation.setItemId(itemId);
        conversation.setBuyerId(buyerId);
        conversation.setSellerId(sellerId);
        conversation.setCreatedAt(LocalDateTime.now());
        conversation.setUpdatedAt(LocalDateTime.now());
        return conversation;
    }

    private ItemBrief item(Long id, Long sellerId, String status) {
        return new ItemBrief(id, sellerId, "商品", new BigDecimal("10.00"), null,
                1L, "分类", status);
    }
}
