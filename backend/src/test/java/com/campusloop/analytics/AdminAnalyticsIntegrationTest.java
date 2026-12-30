package com.campusloop.analytics;

import com.campusloop.common.util.TimeUtils;
import com.campusloop.item.entity.Item;
import com.campusloop.item.entity.ItemCategory;
import com.campusloop.item.mapper.ItemCategoryMapper;
import com.campusloop.item.mapper.ItemMapper;
import com.campusloop.membership.entity.MembershipOrder;
import com.campusloop.membership.enums.MembershipOrderStatus;
import com.campusloop.membership.mapper.MembershipOrderMapper;
import com.campusloop.order.entity.TradeOrder;
import com.campusloop.order.enums.OrderStatus;
import com.campusloop.order.mapper.TradeOrderMapper;
import com.campusloop.security.JwtTokenService;
import com.campusloop.security.LoginUser;
import com.campusloop.support.TestSecurityConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestSecurityConfig.class)
@Transactional
class AdminAnalyticsIntegrationTest {

    private static final long CATEGORY_BOOKS = 9401L;
    private static final long CATEGORY_DIGITAL = 9402L;
    private static final long CATEGORY_SPORTS = 9403L;
    private static final long ITEM_BOOKS = 9411L;
    private static final long ITEM_KEYBOARD = 9412L;
    private static final long ITEM_LAMP = 9413L;
    private static final long ITEM_BALL = 9414L;

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JwtTokenService jwtTokenService;
    @Autowired
    private ItemCategoryMapper categoryMapper;
    @Autowired
    private ItemMapper itemMapper;
    @Autowired
    private TradeOrderMapper tradeOrderMapper;
    @Autowired
    private MembershipOrderMapper membershipOrderMapper;

    @Test
    void overviewAggregatesOnlyCompletedOrdersAndPaidMembershipsInRange() throws Exception {
        seedCategoriesAndItems();
        insertOrder("T-AN-1", ITEM_BOOKS, OrderStatus.COMPLETED, "30.00", at(2026, 12, 10, 10, 0, 0));
        insertOrder("T-AN-2", ITEM_KEYBOARD, OrderStatus.COMPLETED, "20.00", at(2026, 12, 11, 11, 0, 0));
        insertOrder("T-AN-3", ITEM_LAMP, OrderStatus.COMPLETED, "10.00", at(2026, 12, 31, 23, 59, 59));
        insertOrder("T-AN-4", ITEM_BOOKS, OrderStatus.COMPLETED, "99.00", at(2026, 11, 30, 23, 59, 59));
        insertOrder("T-AN-5", ITEM_KEYBOARD, OrderStatus.COMPLETED, "88.00", at(2027, 1, 1, 0, 0, 0));
        insertOrder("T-AN-6", ITEM_BOOKS, OrderStatus.PENDING_CONFIRM, "77.00", null);
        insertOrder("T-AN-7", ITEM_BALL, OrderStatus.COMPLETED, "5.00", at(2026, 12, 12, 12, 0, 0));

        insertMembership("M-AN-1", MembershipOrderStatus.PAID, "9.90", at(2026, 12, 5, 10, 0, 0));
        insertMembership("M-AN-2", MembershipOrderStatus.PAID, "1.50", at(2026, 12, 31, 23, 59, 59));
        insertMembership("M-AN-3", MembershipOrderStatus.PAID, "9.90", at(2027, 1, 1, 0, 0, 0));
        insertMembership("M-AN-4", MembershipOrderStatus.PENDING, "9.90", null);
        insertMembership("M-AN-5", MembershipOrderStatus.FAILED, "9.90", at(2026, 12, 6, 10, 0, 0));
        insertMembership("M-AN-6", MembershipOrderStatus.CANCELLED, "9.90", at(2026, 12, 6, 10, 0, 0));

        mockMvc.perform(get("/api/v1/admin/analytics/overview")
                        .header("Authorization", "Bearer " + bearer(9001L, "ADMIN"))
                        .param("from", "2026-12-01")
                        .param("to", "2026-12-31"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.from").value("2026-12-01"))
                .andExpect(jsonPath("$.data.to").value("2026-12-31"))
                .andExpect(jsonPath("$.data.completedOrderCount").value(4))
                .andExpect(jsonPath("$.data.completedTradeAmount").value("65.00"))
                .andExpect(jsonPath("$.data.membershipRevenue").value("11.40"))
                .andExpect(jsonPath("$.data.membershipOrderCount").value(2))
                .andExpect(jsonPath("$.data.carbonSavedKg").value("10.00"))
                .andExpect(jsonPath("$.data.carbonAssumption")
                        .value("按已完成订单数 × 2.50 kg/单估算；系数为课程演示假设，非真实计量结论"))
                .andExpect(jsonPath("$.data.metricsAvailable").value(true))
                .andExpect(jsonPath("$.data.hotCategories.length()").value(3))
                .andExpect(jsonPath("$.data.hotCategories[0].categoryName").value("数码电子"))
                .andExpect(jsonPath("$.data.hotCategories[0].orderCount").value(2))
                .andExpect(jsonPath("$.data.hotCategories[0].tradeAmount").value("30.00"))
                .andExpect(jsonPath("$.data.hotCategories[1].categoryName").value("图书教材"))
                .andExpect(jsonPath("$.data.hotCategories[1].orderCount").value(1))
                .andExpect(jsonPath("$.data.hotCategories[2].categoryName").value("运动户外"))
                .andExpect(jsonPath("$.data.hotCategories[2].orderCount").value(1))
                .andExpect(jsonPath("$.data.hotCategories[2].tradeAmount").value("5.00"));
    }

    @Test
    void dateRangeIsInclusiveOnStartAndExclusiveOnNextDay() throws Exception {
        seedCategoriesAndItems();
        insertOrder("T-BD-1", ITEM_BOOKS, OrderStatus.COMPLETED, "5.00", at(2026, 12, 1, 0, 0, 0));
        insertOrder("T-BD-2", ITEM_BOOKS, OrderStatus.COMPLETED, "6.00", at(2026, 12, 2, 0, 0, 0));
        insertMembership("M-BD-1", MembershipOrderStatus.PAID, "9.90", at(2026, 12, 1, 0, 0, 0));
        insertMembership("M-BD-2", MembershipOrderStatus.PAID, "9.90", at(2026, 12, 2, 0, 0, 0));

        mockMvc.perform(get("/api/v1/admin/analytics/overview")
                        .header("Authorization", "Bearer " + bearer(9001L, "ADMIN"))
                        .param("from", "2026-12-01")
                        .param("to", "2026-12-01"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.completedOrderCount").value(1))
                .andExpect(jsonPath("$.data.completedTradeAmount").value("5.00"))
                .andExpect(jsonPath("$.data.membershipRevenue").value("9.90"))
                .andExpect(jsonPath("$.data.membershipOrderCount").value(1));
    }

    @Test
    void defaultsToLastThirtyDaysIncludingToday() throws Exception {
        seedCategoriesAndItems();
        LocalDate today = LocalDate.now(TimeUtils.ZONE);
        insertOrder("T-DF-1", ITEM_BOOKS, OrderStatus.COMPLETED, "12.00",
                today.atTime(10, 0));
        insertMembership("M-DF-1", MembershipOrderStatus.PAID, "9.90",
                today.atTime(10, 0));

        mockMvc.perform(get("/api/v1/admin/analytics/overview")
                        .header("Authorization", "Bearer " + bearer(9001L, "ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.from").value(today.minusDays(29).toString()))
                .andExpect(jsonPath("$.data.to").value(today.toString()))
                .andExpect(jsonPath("$.data.completedOrderCount").value(1))
                .andExpect(jsonPath("$.data.membershipRevenue").value("9.90"));
    }

    @Test
    void emptyRangeReturnsZerosAndEmptyHotCategories() throws Exception {
        mockMvc.perform(get("/api/v1/admin/analytics/overview")
                        .header("Authorization", "Bearer " + bearer(9001L, "ADMIN"))
                        .param("from", "2020-01-01")
                        .param("to", "2020-01-31"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.completedOrderCount").value(0))
                .andExpect(jsonPath("$.data.completedTradeAmount").value("0.00"))
                .andExpect(jsonPath("$.data.membershipRevenue").value("0.00"))
                .andExpect(jsonPath("$.data.membershipOrderCount").value(0))
                .andExpect(jsonPath("$.data.hotCategories.length()").value(0))
                .andExpect(jsonPath("$.data.carbonSavedKg").value("0.00"))
                .andExpect(jsonPath("$.data.metricsAvailable").value(true));
    }

    @Test
    void invalidDateRangeAndMalformedDateReturnBadRequest() throws Exception {
        String admin = "Bearer " + bearer(9001L, "ADMIN");
        mockMvc.perform(get("/api/v1/admin/analytics/overview")
                        .header("Authorization", admin)
                        .param("from", "2026-12-31")
                        .param("to", "2026-12-01"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").value("统计开始日期不能晚于结束日期"));

        mockMvc.perform(get("/api/v1/admin/analytics/overview")
                        .header("Authorization", admin)
                        .param("from", "2026-13-40"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));
    }

    @Test
    void nonAdminRolesAreForbiddenAndAnonymousIsUnauthorized() throws Exception {
        mockMvc.perform(get("/api/v1/admin/analytics/overview")
                        .header("Authorization", "Bearer " + bearer(9002L, "USER")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403));

        mockMvc.perform(get("/api/v1/admin/analytics/overview")
                        .header("Authorization", "Bearer " + bearer(9003L, "MERCHANT")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403));

        mockMvc.perform(get("/api/v1/admin/analytics/overview"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(401));
    }

    private String bearer(long userId, String role) {
        return jwtTokenService.generate(new LoginUser(userId, "user-" + userId, role));
    }

    private void seedCategoriesAndItems() {
        LocalDateTime now = TimeUtils.now();
        insertCategory(CATEGORY_BOOKS, "图书教材", now);
        insertCategory(CATEGORY_DIGITAL, "数码电子", now);
        insertCategory(CATEGORY_SPORTS, "运动户外", now);
        insertItem(ITEM_BOOKS, CATEGORY_BOOKS, "高数教材", "30.00", now);
        insertItem(ITEM_KEYBOARD, CATEGORY_DIGITAL, "机械键盘", "20.00", now);
        insertItem(ITEM_LAMP, CATEGORY_DIGITAL, "台灯", "10.00", now);
        insertItem(ITEM_BALL, CATEGORY_SPORTS, "篮球", "15.00", now);
    }

    private void insertCategory(long id, String name, LocalDateTime now) {
        ItemCategory category = new ItemCategory();
        category.setId(id);
        category.setName(name);
        category.setSortOrder(1);
        category.setCreatedAt(now);
        category.setUpdatedAt(now);
        categoryMapper.insert(category);
    }

    private void insertItem(long id, long categoryId, String title, String price, LocalDateTime now) {
        Item item = new Item();
        item.setId(id);
        item.setSellerId(9501L);
        item.setCategoryId(categoryId);
        item.setTitle(title);
        item.setSummary("运营统计测试商品");
        item.setDescription("<p>运营统计测试商品</p>");
        item.setPrice(new BigDecimal(price));
        item.setConditionLevel("GOOD");
        item.setStatus("SOLD");
        item.setViewCount(0);
        item.setCreatedAt(now);
        item.setUpdatedAt(now);
        itemMapper.insert(item);
    }

    private void insertOrder(String orderNo, long itemId, OrderStatus status,
                             String price, LocalDateTime completedAt) {
        LocalDateTime now = TimeUtils.now();
        TradeOrder order = new TradeOrder();
        order.setOrderNo(orderNo);
        order.setItemId(itemId);
        order.setBuyerId(9502L);
        order.setSellerId(9501L);
        order.setPrice(new BigDecimal(price));
        order.setStatus(status);
        order.setCompletedAt(completedAt);
        order.setCreatedAt(now);
        order.setUpdatedAt(now);
        tradeOrderMapper.insert(order);
    }

    private void insertMembership(String orderNo, MembershipOrderStatus status,
                                  String amount, LocalDateTime paidAt) {
        LocalDateTime now = TimeUtils.now();
        MembershipOrder order = new MembershipOrder();
        order.setOrderNo(orderNo);
        order.setUserId(9502L);
        order.setPlanCode("MONTHLY");
        order.setPlanName("月度会员");
        order.setAmount(new BigDecimal(amount));
        order.setDurationDays(30);
        order.setStatus(status);
        order.setPaidAt(paidAt);
        if (status == MembershipOrderStatus.PAID) {
            order.setValidFrom(paidAt);
            order.setValidUntil(paidAt.plusDays(30));
        }
        order.setCreatedAt(now);
        order.setUpdatedAt(now);
        membershipOrderMapper.insert(order);
    }

    private LocalDateTime at(int year, int month, int day, int hour, int minute, int second) {
        return LocalDateTime.of(year, month, day, hour, minute, second);
    }
}
