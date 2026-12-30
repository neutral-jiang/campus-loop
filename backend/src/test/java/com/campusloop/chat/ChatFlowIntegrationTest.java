package com.campusloop.chat;

import com.campusloop.chat.entity.Conversation;
import com.campusloop.chat.entity.Message;
import com.campusloop.chat.mapper.ConversationMapper;
import com.campusloop.chat.mapper.MessageMapper;
import com.campusloop.common.util.TimeUtils;
import com.campusloop.item.entity.Item;
import com.campusloop.item.entity.ItemCategory;
import com.campusloop.item.enums.ItemStatus;
import com.campusloop.item.mapper.ItemCategoryMapper;
import com.campusloop.item.mapper.ItemMapper;
import com.campusloop.security.JwtTokenService;
import com.campusloop.security.LoginUser;
import com.campusloop.support.TestSecurityConfig;
import com.campusloop.user.entity.SysUser;
import com.campusloop.user.mapper.UserMapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestSecurityConfig.class)
@Transactional
class ChatFlowIntegrationTest {

    private static final long BUYER = 8401L;
    private static final long OTHER = 8402L;
    private static final long SELLER = 8403L;
    private static final long ADMIN = 8404L;
    private static final long CATEGORY = 9500L;
    private static final long ITEM = 9501L;
    private static final long OFF_SHELF_ITEM = 9502L;
    private static final long SELF_ITEM = 9503L;

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private JwtTokenService jwtTokenService;
    @Autowired
    private UserMapper userMapper;
    @Autowired
    private ItemCategoryMapper categoryMapper;
    @Autowired
    private ItemMapper itemMapper;
    @Autowired
    private ConversationMapper conversationMapper;
    @Autowired
    private MessageMapper messageMapper;

    @BeforeEach
    void seedChatData() {
        insertUser(BUYER, "chat_buyer", "聊天买家", "USER");
        insertUser(OTHER, "chat_other", "聊天路人", "USER");
        insertUser(SELLER, "chat_seller", "聊天商家", "MERCHANT");
        insertUser(ADMIN, "chat_admin", "聊天管理员", "ADMIN");

        ItemCategory category = new ItemCategory();
        category.setId(CATEGORY);
        category.setName("会话测试分类");
        category.setSortOrder(1);
        category.setCreatedAt(TimeUtils.now());
        category.setUpdatedAt(TimeUtils.now());
        categoryMapper.insert(category);

        insertItem(ITEM, SELLER, ItemStatus.ON_SALE.name(), "会话联调教材");
        insertItem(OFF_SHELF_ITEM, SELLER, ItemStatus.OFF_SHELF.name(), "会话下架商品");
        // 构造卖家=当前 USER 的异常数据，验证服务自身的“不能和自己发起会话”校验。
        insertItem(SELF_ITEM, BUYER, ItemStatus.ON_SALE.name(), "自己的商品");
    }

    @Test
    void createConversationIsIdempotentAndVisibleToBothParticipants() throws Exception {
        MvcResult first = mockMvc.perform(post("/api/v1/conversations")
                        .header("Authorization", bearer(BUYER, "USER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("itemId", ITEM))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.itemId").value(String.valueOf(ITEM)))
                .andExpect(jsonPath("$.data.itemTitle").value("会话联调教材"))
                .andExpect(jsonPath("$.data.counterpart.id").value(String.valueOf(SELLER)))
                .andExpect(jsonPath("$.data.counterpart.nickname").value("聊天商家"))
                .andExpect(jsonPath("$.data.unreadCount").value(0))
                .andReturn();
        String conversationId = body(first).path("data").path("id").asText();

        MvcResult repeated = mockMvc.perform(post("/api/v1/conversations")
                        .header("Authorization", bearer(BUYER, "USER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("itemId", ITEM))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(conversationId))
                .andReturn();
        assertEquals(conversationId, body(repeated).path("data").path("id").asText());
        assertEquals(1L, conversationMapper.selectCount(null));

        mockMvc.perform(get("/api/v1/conversations")
                        .header("Authorization", bearer(BUYER, "USER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].counterpart.id").value(String.valueOf(SELLER)));
        mockMvc.perform(get("/api/v1/conversations")
                        .header("Authorization", bearer(SELLER, "MERCHANT")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].counterpart.id").value(String.valueOf(BUYER)));
        mockMvc.perform(get("/api/v1/conversations")
                        .header("Authorization", bearer(OTHER, "USER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(0));

        mockMvc.perform(get("/api/v1/conversations/{id}", conversationId)
                        .header("Authorization", bearer(OTHER, "USER")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403));
        mockMvc.perform(get("/api/v1/conversations/{id}", conversationId)
                        .header("Authorization", bearer(ADMIN, "ADMIN")))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/conversations/{id}", conversationId))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void messagesArePagedNewestFirstAndUnreadOnlyChangesForReceiver() throws Exception {
        String conversationId = createConversation();

        mockMvc.perform(post("/api/v1/conversations/{id}/messages", conversationId)
                        .header("Authorization", bearer(BUYER, "USER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("content", "第一条消息"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content").value("第一条消息"))
                .andExpect(jsonPath("$.data.senderId").value(String.valueOf(BUYER)))
                .andExpect(jsonPath("$.data.receiverId").value(String.valueOf(SELLER)))
                .andExpect(jsonPath("$.data.isRead").value(false));
        mockMvc.perform(post("/api/v1/conversations/{id}/messages", conversationId)
                        .header("Authorization", bearer(BUYER, "USER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("content", "第二条消息"))))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/conversations")
                        .header("Authorization", bearer(BUYER, "USER")))
                .andExpect(jsonPath("$.data.items[0].unreadCount").value(0))
                .andExpect(jsonPath("$.data.items[0].lastMessage").value("第二条消息"));
        mockMvc.perform(get("/api/v1/conversations")
                        .header("Authorization", bearer(SELLER, "MERCHANT")))
                .andExpect(jsonPath("$.data.items[0].unreadCount").value(2));

        mockMvc.perform(get("/api/v1/conversations/{id}/messages", conversationId)
                        .param("page", "1").param("pageSize", "1")
                        .header("Authorization", bearer(SELLER, "MERCHANT")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(2))
                .andExpect(jsonPath("$.data.items[0].content").value("第二条消息"));

        // GET 消息是只读的，不应偷偷把未读置为已读。
        mockMvc.perform(get("/api/v1/conversations")
                        .header("Authorization", bearer(SELLER, "MERCHANT")))
                .andExpect(jsonPath("$.data.items[0].unreadCount").value(2));

        mockMvc.perform(post("/api/v1/conversations/{id}/read", conversationId)
                        .header("Authorization", bearer(SELLER, "MERCHANT")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.unreadCount").value(0));
        mockMvc.perform(get("/api/v1/conversations")
                        .header("Authorization", bearer(SELLER, "MERCHANT")))
                .andExpect(jsonPath("$.data.items[0].unreadCount").value(0));

        mockMvc.perform(post("/api/v1/conversations/{id}/messages", conversationId)
                        .header("Authorization", bearer(SELLER, "MERCHANT"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("content", "可以，周末交易"))))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/conversations")
                        .header("Authorization", bearer(BUYER, "USER")))
                .andExpect(jsonPath("$.data.items[0].unreadCount").value(1))
                .andExpect(jsonPath("$.data.items[0].lastMessage").value("可以，周末交易"));
        mockMvc.perform(get("/api/v1/conversations/{id}/messages", conversationId)
                        .header("Authorization", bearer(BUYER, "USER")))
                .andExpect(jsonPath("$.data.items[0].content").value("可以，周末交易"));
        mockMvc.perform(post("/api/v1/conversations/{id}/read", conversationId)
                        .header("Authorization", bearer(BUYER, "USER")))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/conversations")
                        .header("Authorization", bearer(BUYER, "USER")))
                .andExpect(jsonPath("$.data.items[0].unreadCount").value(0));

        assertEquals(3L, messageMapper.selectCount(null));
        assertEquals("可以，周末交易", conversationMapper.selectById(Long.valueOf(conversationId)).getLastMessage());
    }

    @Test
    void validationStateAndRoleRulesAreEnforced() throws Exception {
        mockMvc.perform(post("/api/v1/conversations")
                        .header("Authorization", bearer(SELLER, "MERCHANT"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("itemId", ITEM))))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/conversations")
                        .header("Authorization", bearer(BUYER, "USER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of())))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/v1/conversations")
                        .header("Authorization", bearer(BUYER, "USER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("itemId", OFF_SHELF_ITEM))))
                .andExpect(status().isConflict());
        mockMvc.perform(post("/api/v1/conversations")
                        .header("Authorization", bearer(BUYER, "USER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("itemId", SELF_ITEM))))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/conversations")
                        .header("Authorization", bearer(BUYER, "USER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("itemId", 999999L))))
                .andExpect(status().isNotFound());

        String conversationId = createConversation();
        mockMvc.perform(get("/api/v1/conversations/{id}/messages", conversationId)
                        .header("Authorization", bearer(OTHER, "USER")))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/conversations/{id}/messages", conversationId)
                        .header("Authorization", bearer(OTHER, "USER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("content", "越权消息"))))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/conversations/{id}/read", conversationId)
                        .header("Authorization", bearer(OTHER, "USER")))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/conversations/{id}/messages", conversationId)
                        .header("Authorization", bearer(BUYER, "USER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("content", "   "))))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/v1/conversations/{id}/messages", conversationId)
                        .header("Authorization", bearer(BUYER, "USER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("content", "字".repeat(1001)))))
                .andExpect(status().isBadRequest());

        Item item = itemMapper.selectById(ITEM);
        item.setStatus(ItemStatus.OFF_SHELF.name());
        itemMapper.updateById(item);
        mockMvc.perform(post("/api/v1/conversations")
                        .header("Authorization", bearer(BUYER, "USER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("itemId", ITEM))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(conversationId));
    }

    @Test
    void sameSecondMessagesKeepStableDescendingIdPagination() throws Exception {
        String conversationId = createConversation();
        LocalDateTime sameTime = TimeUtils.now();

        Message first = new Message();
        first.setConversationId(Long.valueOf(conversationId));
        first.setSenderId(BUYER);
        first.setReceiverId(SELLER);
        first.setContent("同秒第一条");
        first.setIsRead(0);
        first.setCreatedAt(sameTime);
        messageMapper.insert(first);

        Message second = new Message();
        second.setConversationId(Long.valueOf(conversationId));
        second.setSenderId(BUYER);
        second.setReceiverId(SELLER);
        second.setContent("同秒第二条");
        second.setIsRead(0);
        second.setCreatedAt(sameTime);
        messageMapper.insert(second);

        mockMvc.perform(get("/api/v1/conversations/{id}/messages", conversationId)
                        .param("page", "1").param("pageSize", "1")
                        .header("Authorization", bearer(BUYER, "USER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].content").value("同秒第二条"));
        mockMvc.perform(get("/api/v1/conversations/{id}/messages", conversationId)
                        .param("page", "2").param("pageSize", "1")
                        .header("Authorization", bearer(BUYER, "USER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].content").value("同秒第一条"));
        assertTrue(first.getId() < second.getId());
    }

    private String createConversation() throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/conversations")
                        .header("Authorization", bearer(BUYER, "USER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("itemId", ITEM))))
                .andExpect(status().isOk())
                .andReturn();
        return body(result).path("data").path("id").asText();
    }

    private JsonNode body(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    private String json(Object value) throws Exception {
        return objectMapper.writeValueAsString(value);
    }

    private String bearer(long userId, String role) {
        return "Bearer " + jwtTokenService.generate(new LoginUser(userId, "user-" + userId, role));
    }

    private void insertUser(long id, String username, String nickname, String role) {
        LocalDateTime now = TimeUtils.now();
        SysUser user = new SysUser();
        user.setId(id);
        user.setUsername(username);
        user.setPasswordHash("$2a$10$abcdefghijklmnopqrstuvABCDEFGHIJKLMNOPQRSTUVWXYZ01234");
        user.setNickname(nickname);
        user.setRole(role);
        user.setStatus("ACTIVE");
        user.setReputationScore(100);
        user.setCreatedAt(now);
        user.setUpdatedAt(now);
        userMapper.insert(user);
    }

    private void insertItem(long id, long sellerId, String status, String title) {
        LocalDateTime now = TimeUtils.now();
        Item item = new Item();
        item.setId(id);
        item.setSellerId(sellerId);
        item.setCategoryId(CATEGORY);
        item.setTitle(title);
        item.setSummary("站内信集成测试");
        item.setDescription("<p>站内信集成测试</p>");
        item.setPrice(new BigDecimal("12.00"));
        item.setConditionLevel("GOOD");
        item.setStatus(status);
        item.setViewCount(0);
        item.setCreatedAt(now);
        item.setUpdatedAt(now);
        itemMapper.insert(item);
    }
}
