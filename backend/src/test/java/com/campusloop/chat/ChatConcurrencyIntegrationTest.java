package com.campusloop.chat;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.campusloop.chat.dto.ConversationCreateRequest;
import com.campusloop.chat.entity.Conversation;
import com.campusloop.chat.entity.Message;
import com.campusloop.chat.mapper.ConversationMapper;
import com.campusloop.chat.mapper.MessageMapper;
import com.campusloop.chat.service.ChatService;
import com.campusloop.common.util.TimeUtils;
import com.campusloop.item.entity.Item;
import com.campusloop.item.entity.ItemCategory;
import com.campusloop.item.enums.ItemStatus;
import com.campusloop.item.mapper.ItemCategoryMapper;
import com.campusloop.item.mapper.ItemMapper;
import com.campusloop.support.TestSecurityConfig;
import com.campusloop.user.entity.SysUser;
import com.campusloop.user.mapper.UserMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

import javax.sql.DataSource;
import java.math.BigDecimal;
import java.sql.Connection;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;

@SpringBootTest(properties = "spring.datasource.hikari.transaction-isolation=TRANSACTION_REPEATABLE_READ")
@ActiveProfiles("test")
@Import(TestSecurityConfig.class)
class ChatConcurrencyIntegrationTest {

    private static final long BUYER = 8451L;
    private static final long SELLER = 8452L;
    private static final long CATEGORY = 9550L;
    private static final long ITEM = 9551L;

    @Autowired
    private ChatService chatService;
    @Autowired
    private ConversationMapper conversationMapper;
    @Autowired
    private MessageMapper messageMapper;
    @Autowired
    private ItemMapper itemMapper;
    @Autowired
    private ItemCategoryMapper categoryMapper;
    @Autowired
    private UserMapper userMapper;
    @Autowired
    private DataSource dataSource;

    @BeforeEach
    void seed() {
        LocalDateTime now = TimeUtils.now();
        insertUser(BUYER, "chat_conc_buyer", "并发买家", "USER");
        insertUser(SELLER, "chat_conc_seller", "并发商家", "MERCHANT");

        ItemCategory category = new ItemCategory();
        category.setId(CATEGORY);
        category.setName("并发会话分类");
        category.setSortOrder(1);
        category.setCreatedAt(now);
        category.setUpdatedAt(now);
        categoryMapper.insert(category);

        Item item = new Item();
        item.setId(ITEM);
        item.setSellerId(SELLER);
        item.setCategoryId(CATEGORY);
        item.setTitle("并发会话商品");
        item.setSummary("并发进入同一会话");
        item.setDescription("<p>并发进入同一会话</p>");
        item.setPrice(new BigDecimal("8.00"));
        item.setConditionLevel("GOOD");
        item.setStatus(ItemStatus.ON_SALE.name());
        item.setViewCount(0);
        item.setCreatedAt(now);
        item.setUpdatedAt(now);
        itemMapper.insert(item);
    }

    @AfterEach
    void cleanup() {
        List<Conversation> conversations = conversationMapper.selectList(
                new LambdaQueryWrapper<Conversation>().eq(Conversation::getItemId, ITEM));
        if (!conversations.isEmpty()) {
            messageMapper.delete(new LambdaQueryWrapper<Message>().in(Message::getConversationId,
                    conversations.stream().map(Conversation::getId).toList()));
            conversationMapper.delete(new LambdaQueryWrapper<Conversation>().eq(Conversation::getItemId, ITEM));
        }
        itemMapper.deleteById(ITEM);
        categoryMapper.deleteById(CATEGORY);
        userMapper.deleteById(BUYER);
        userMapper.deleteById(SELLER);
    }

    @Test
    void concurrentCreateReturnsTheSingleWinningConversation() throws Exception {
        // 与生产 MySQL InnoDB 默认隔离级别一致；createConversation 自身显式使用 READ_COMMITTED。
        try (Connection connection = dataSource.getConnection()) {
            assertEquals(Connection.TRANSACTION_REPEATABLE_READ, connection.getTransactionIsolation());
        }

        int threads = 8;
        ExecutorService executor = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch go = new CountDownLatch(1);
        try {
            Callable<String> task = () -> {
                ready.countDown();
                go.await(5, TimeUnit.SECONDS);
                return chatService.createConversation(BUYER, "USER",
                        new ConversationCreateRequest(ITEM)).id();
            };
            List<Future<String>> futures = new ArrayList<>();
            for (int i = 0; i < threads; i++) {
                futures.add(executor.submit(task));
            }
            ready.await(5, TimeUnit.SECONDS);
            go.countDown();

            Set<String> ids = new HashSet<>();
            for (Future<String> future : futures) {
                ids.add(future.get(15, TimeUnit.SECONDS));
            }

            assertEquals(1, ids.size());
            assertEquals(1L, conversationMapper.selectCount(
                    new LambdaQueryWrapper<Conversation>()
                            .eq(Conversation::getItemId, ITEM)
                            .eq(Conversation::getBuyerId, BUYER)));
        } finally {
            executor.shutdownNow();
        }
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
}
