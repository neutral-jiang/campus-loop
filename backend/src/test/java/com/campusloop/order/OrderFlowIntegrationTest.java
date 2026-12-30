package com.campusloop.order;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.campusloop.analytics.api.HotCategory;
import com.campusloop.analytics.api.PlatformMetricsProvider;
import com.campusloop.analytics.api.TradeMetrics;
import com.campusloop.analytics.service.AnalyticsService;
import com.campusloop.analytics.vo.AnalyticsOverviewView;
import com.campusloop.common.util.TimeUtils;
import com.campusloop.item.entity.Item;
import com.campusloop.item.entity.ItemCategory;
import com.campusloop.item.entity.ItemImage;
import com.campusloop.item.enums.ItemStatus;
import com.campusloop.item.mapper.ItemCategoryMapper;
import com.campusloop.item.mapper.ItemImageMapper;
import com.campusloop.item.mapper.ItemMapper;
import com.campusloop.membership.entity.MembershipOrder;
import com.campusloop.membership.enums.MembershipOrderStatus;
import com.campusloop.membership.enums.MembershipPlan;
import com.campusloop.membership.mapper.MembershipOrderMapper;
import com.campusloop.order.entity.TradeOrder;
import com.campusloop.order.mapper.TradeOrderMapper;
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
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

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
class OrderFlowIntegrationTest {

    private static final long BUYER = 8101L;
    private static final long OTHER_USER = 8102L;
    private static final long SELLER = 8201L;
    private static final long ITEM = 9303L;

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private JwtTokenService jwtTokenService;
    @Autowired
    private UserMapper userMapper;
    @Autowired
    private ItemMapper itemMapper;
    @Autowired
    private ItemCategoryMapper categoryMapper;
    @Autowired
    private ItemImageMapper imageMapper;
    @Autowired
    private MembershipOrderMapper membershipOrderMapper;
    @Autowired
    private TradeOrderMapper tradeOrderMapper;
    @Autowired
    private PlatformMetricsProvider metricsProvider;
    @Autowired
    private AnalyticsService analyticsService;

    @BeforeEach
    void seedOrderData() {
        LocalDateTime now = TimeUtils.now();
        insertUser(BUYER, "buyer_8101", "买家甲", "USER");
        insertUser(OTHER_USER, "buyer_8102", "买家乙", "USER");
        insertUser(SELLER, "seller_8201", "商家甲", "MERCHANT");

        MembershipOrder membership = new MembershipOrder();
        membership.setOrderNo("MO-IT-8101");
        membership.setUserId(BUYER);
        membership.setPlanCode(MembershipPlan.MONTHLY.getCode());
        membership.setPlanName(MembershipPlan.MONTHLY.getPlanName());
        membership.setAmount(new BigDecimal("9.90"));
        membership.setDurationDays(30);
        membership.setStatus(MembershipOrderStatus.PAID);
        membership.setValidFrom(now.minusDays(1));
        membership.setValidUntil(now.plusDays(29));
        membership.setPaidAt(now.minusDays(1));
        membership.setCreatedAt(now.minusDays(1));
        membership.setUpdatedAt(now.minusDays(1));
        membershipOrderMapper.insert(membership);

        ItemCategory category = new ItemCategory();
        category.setId(9301L);
        category.setName("图书教材");
        category.setSortOrder(1);
        category.setCreatedAt(now);
        category.setUpdatedAt(now);
        categoryMapper.insert(category);

        Item item = new Item();
        item.setId(ITEM);
        item.setSellerId(SELLER);
        item.setCategoryId(9301L);
        item.setTitle("订单联调教材");
        item.setSummary("订单流程测试");
        item.setDescription("<p>订单流程测试</p>");
        item.setPrice(new BigDecimal("28.50"));
        item.setConditionLevel("GOOD");
        item.setStatus(ItemStatus.ON_SALE.name());
        item.setViewCount(0);
        item.setCreatedAt(now);
        item.setUpdatedAt(now);
        itemMapper.insert(item);

        ItemImage image = new ItemImage();
        image.setItemId(ITEM);
        image.setImageUrl("/uploads/order-test.png");
        image.setSortOrder(1);
        image.setCreatedAt(now);
        imageMapper.insert(image);
    }

    @Test
    void buyerCreateMerchantConfirmBuyerComplete() throws Exception {
        JsonNode created = createOrder(BUYER, ITEM);
        String orderId = created.path("data").path("id").asText();
        assertEquals("PENDING_CONFIRM", created.path("data").path("status").asText());
        assertEquals("28.50", created.path("data").path("price").asText());
        assertEquals("订单联调教材", created.path("data").path("itemTitle").asText());
        assertEquals("商家甲", created.path("data").path("sellerNickname").asText());

        mockMvc.perform(get("/api/v1/items/{id}", ITEM))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(404));

        mockMvc.perform(post("/api/v1/orders/{id}/confirm", orderId)
                        .header("Authorization", bearer(SELLER, "MERCHANT")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CONFIRMED"));
        assertEquals(ItemStatus.LOCKED.name(), itemMapper.selectById(ITEM).getStatus());

        mockMvc.perform(post("/api/v1/orders/{id}/complete", orderId)
                        .header("Authorization", bearer(BUYER, "USER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("COMPLETED"));
        assertEquals(ItemStatus.SOLD.name(), itemMapper.selectById(ITEM).getStatus());

        LocalDateTime metricNow = TimeUtils.now();
        TradeMetrics tradeMetrics = metricsProvider.tradeMetrics(
                metricNow.minusMinutes(1), metricNow.plusMinutes(1));
        assertEquals(1, tradeMetrics.completedOrderCount());
        assertEquals(new BigDecimal("28.50"), tradeMetrics.completedTradeAmount());
        List<HotCategory> hotCategories = metricsProvider.hotCategories(
                metricNow.minusMinutes(1), metricNow.plusMinutes(1));
        assertEquals(1, hotCategories.size());
        assertEquals("图书教材", hotCategories.getFirst().categoryName());
        assertEquals(1, hotCategories.getFirst().orderCount());

        AnalyticsOverviewView overview = analyticsService.overview(
                LocalDate.now(TimeUtils.ZONE), LocalDate.now(TimeUtils.ZONE));
        assertEquals(1, overview.completedOrderCount());
        assertTrue(overview.metricsAvailable());

        mockMvc.perform(post("/api/v1/orders/{id}/complete", orderId)
                        .header("Authorization", bearer(BUYER, "USER")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(409));
        assertEquals(1L, tradeOrderMapper.selectCount(
                new LambdaQueryWrapper<TradeOrder>().eq(TradeOrder::getItemId, ITEM)));
    }

    @Test
    void rejectAndCancelReleaseItemForReuse() throws Exception {
        JsonNode first = createOrder(BUYER, ITEM);
        String firstId = first.path("data").path("id").asText();
        mockMvc.perform(post("/api/v1/orders/{id}/reject", firstId)
                        .header("Authorization", bearer(SELLER, "MERCHANT"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"rejectReason\":\"商品已售出\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("REJECTED"))
                .andExpect(jsonPath("$.data.rejectReason").value("商品已售出"));
        assertEquals(ItemStatus.ON_SALE.name(), itemMapper.selectById(ITEM).getStatus());

        JsonNode second = createOrder(BUYER, ITEM);
        String secondId = second.path("data").path("id").asText();
        mockMvc.perform(post("/api/v1/orders/{id}/cancel", secondId)
                        .header("Authorization", bearer(BUYER, "USER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CANCELLED"));
        assertEquals(ItemStatus.ON_SALE.name(), itemMapper.selectById(ITEM).getStatus());
    }

    @Test
    void secondOrderOnLockedItemIsRejectedWithoutExtraRow() throws Exception {
        createOrder(BUYER, ITEM);

        mockMvc.perform(post("/api/v1/orders")
                        .header("Authorization", bearer(OTHER_USER, "USER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"itemId\":" + ITEM + "}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/orders")
                        .header("Authorization", bearer(BUYER, "USER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"itemId\":" + ITEM + "}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(409));

        assertEquals(1L, tradeOrderMapper.selectCount(
                new LambdaQueryWrapper<TradeOrder>().eq(TradeOrder::getItemId, ITEM)));
        assertEquals(ItemStatus.LOCKED.name(), itemMapper.selectById(ITEM).getStatus());
    }

    @Test
    void unauthorizedRolesAndNonParticipantsAreRejected() throws Exception {
        mockMvc.perform(post("/api/v1/orders")
                        .header("Authorization", bearer(SELLER, "MERCHANT"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"itemId\":" + ITEM + "}"))
                .andExpect(status().isForbidden());

        JsonNode created = createOrder(BUYER, ITEM);
        String orderId = created.path("data").path("id").asText();

        mockMvc.perform(post("/api/v1/orders/{id}/confirm", orderId)
                        .header("Authorization", bearer(BUYER, "USER")))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/orders/{id}", orderId)
                        .header("Authorization", bearer(OTHER_USER, "USER")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(404));

        mockMvc.perform(get("/api/v1/orders/{id}", orderId)
                        .header("Authorization", bearer(SELLER, "MERCHANT")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PENDING_CONFIRM"));
    }

    private JsonNode createOrder(long userId, long itemId) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/orders")
                        .header("Authorization", bearer(userId, "USER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"itemId\":" + itemId + "}"))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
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
}
