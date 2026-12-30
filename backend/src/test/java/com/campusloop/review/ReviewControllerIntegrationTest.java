package com.campusloop.review;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.campusloop.item.entity.Item;
import com.campusloop.item.entity.ItemImage;
import com.campusloop.item.enums.ItemStatus;
import com.campusloop.item.mapper.ItemImageMapper;
import com.campusloop.item.mapper.ItemMapper;
import com.campusloop.order.entity.TradeOrder;
import com.campusloop.order.enums.OrderStatus;
import com.campusloop.order.mapper.TradeOrderMapper;
import com.campusloop.review.entity.Review;
import com.campusloop.review.mapper.ReviewMapper;
import com.campusloop.security.JwtTokenService;
import com.campusloop.security.LoginUser;
import com.campusloop.support.TestSecurityConfig;
import com.campusloop.user.entity.SysUser;
import com.campusloop.user.mapper.UserMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.SpyBean;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 评价接口集成测试：真实 H2 review/trade_order 表与真实订单资格查询服务。 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestSecurityConfig.class)
@Transactional
class ReviewControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JwtTokenService jwtTokenService;
    @SpyBean
    private ReviewMapper reviewMapper;
    @Autowired
    private TradeOrderMapper tradeOrderMapper;
    @Autowired
    private ItemMapper itemMapper;
    @Autowired
    private ItemImageMapper itemImageMapper;
    @Autowired
    private UserMapper userMapper;

    private String token(long userId) {
        return jwtTokenService.generate(new LoginUser(userId, "user-" + userId, "USER"));
    }

    @BeforeEach
    void seedReviews() {
        insertReview(1001L, 303L, 101L, 202L, 5, "好评");
        insertReview(1002L, 303L, 102L, 202L, 3, "一般");
    }

    @Test
    void publicSummaryReturnsAverageAndCount() throws Exception {
        mockMvc.perform(get("/api/v1/merchants/202/reputation"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.sellerId").value("202"))
                .andExpect(jsonPath("$.data.reviewCount").value(2))
                .andExpect(jsonPath("$.data.averageRating").value("4.0"));
    }

    @Test
    void publicSummaryForUnknownSellerIsNullAverage() throws Exception {
        mockMvc.perform(get("/api/v1/merchants/888/reputation"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.sellerId").value("888"))
                .andExpect(jsonPath("$.data.reviewCount").value(0))
                .andExpect(jsonPath("$.data.averageRating").isEmpty());
    }

    @Test
    void publicListByItemReturnsSeededReviews() throws Exception {
        mockMvc.perform(get("/api/v1/items/303/reviews")
                        .param("page", "1").param("pageSize", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(2));
    }

    @Test
    void publicListIncludesBuyerNicknameFromUserDomain() throws Exception {
        insertUser(101L, "buyer101", "同学甲");
        insertUser(102L, "buyer102", "同学乙");

        mockMvc.perform(get("/api/v1/items/303/reviews")
                        .param("page", "1").param("pageSize", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[?(@.reviewerId == '101')].buyerNickname")
                        .value(org.hamcrest.Matchers.hasItem("同学甲")))
                .andExpect(jsonPath("$.data.items[?(@.reviewerId == '102')].buyerNickname")
                        .value(org.hamcrest.Matchers.hasItem("同学乙")));
    }

    @Test
    void publicListSupportsEmptyResultAndPaginationBoundaries() throws Exception {
        mockMvc.perform(get("/api/v1/items/404/reviews"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(0))
                .andExpect(jsonPath("$.data.items.length()").value(0));

        mockMvc.perform(get("/api/v1/items/303/reviews")
                        .param("page", "1").param("pageSize", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(2))
                .andExpect(jsonPath("$.data.items.length()").value(1));
        mockMvc.perform(get("/api/v1/items/303/reviews")
                        .param("page", "2").param("pageSize", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(2))
                .andExpect(jsonPath("$.data.items.length()").value(1));
        mockMvc.perform(get("/api/v1/items/303/reviews")
                        .param("page", "99").param("pageSize", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(2))
                .andExpect(jsonPath("$.data.items.length()").value(0));
        mockMvc.perform(get("/api/v1/items/303/reviews")
                        .param("page", "1").param("pageSize", "101"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void submitRejectsAnonymous() throws Exception {
        mockMvc.perform(post("/api/v1/reviews")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orderId\":1001,\"rating\":5}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(401));
    }

    @Test
    void reviewEndpointsRejectMerchantAndAdminRoles() throws Exception {
        String merchantToken = jwtTokenService.generate(new LoginUser(301L, "merchant", "MERCHANT"));
        String adminToken = jwtTokenService.generate(new LoginUser(302L, "admin", "ADMIN"));

        mockMvc.perform(post("/api/v1/reviews")
                        .header("Authorization", "Bearer " + merchantToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orderId\":3001,\"rating\":5}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/reviews/reviewable-orders")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void submitRejectsInvalidRatingAndLongContent() throws Exception {
        mockMvc.perform(post("/api/v1/reviews")
                        .header("Authorization", "Bearer " + token(101L))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orderId\":2001,\"rating\":6}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/v1/reviews")
                        .header("Authorization", "Bearer " + token(101L))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orderId\":2001,\"rating\":5,\"content\":\"" + "a".repeat(501) + "\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void submitRejectsCrossUserAccessWith403() throws Exception {
        insertOrder(3001L, 101L, 202L, 303L, OrderStatus.COMPLETED);

        mockMvc.perform(post("/api/v1/reviews")
                        .header("Authorization", "Bearer " + token(999L))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orderId\":3001,\"rating\":5}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403));

        assertEquals(0, reviewMapper.selectCount(new LambdaQueryWrapper<Review>()
                .eq(Review::getOrderId, 3001L)));
    }

    @Test
    void submitRejectsNotCompletedOrderWith409() throws Exception {
        insertOrder(3002L, 101L, 202L, 303L, OrderStatus.CONFIRMED);

        mockMvc.perform(post("/api/v1/reviews")
                        .header("Authorization", "Bearer " + token(101L))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orderId\":3002,\"rating\":5}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(409));
    }

    @Test
    void submitRejectsMissingOrderWith404() throws Exception {
        mockMvc.perform(post("/api/v1/reviews")
                        .header("Authorization", "Bearer " + token(101L))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orderId\":99999,\"rating\":5}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(404));
    }

    @Test
    void realUniqueViolationBypassingPrecheckReturns409() throws Exception {
        insertOrder(1001L, 101L, 202L, 303L, OrderStatus.COMPLETED);
        // 强制绕过应用层预查询，真实撞上 H2 的 uk_review_order 唯一约束。
        doReturn(0L).when(reviewMapper).selectCount(any());

        mockMvc.perform(post("/api/v1/reviews")
                        .header("Authorization", "Bearer " + token(101L))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orderId\":1001,\"rating\":4,\"content\":\"并发重复\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(409))
                .andExpect(jsonPath("$.message").value("该订单已评价，不可重复提交"));
    }

    @Test
    void reviewContentIsStoredAndReturnedAsPlainText() throws Exception {
        insertOrder(3010L, 101L, 202L, 303L, OrderStatus.COMPLETED);
        String plainText = "<script>alert(1)</script> 纯文本评价 <b>标签</b>";

        mockMvc.perform(post("/api/v1/reviews")
                        .header("Authorization", "Bearer " + token(101L))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orderId\":3010,\"rating\":5,\"content\":\"" + plainText + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content").value(plainText));

        mockMvc.perform(get("/api/v1/items/303/reviews")
                        .param("page", "1").param("pageSize", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[?(@.orderId == '3010')].content")
                        .value(org.hamcrest.Matchers.hasItem(plainText)));
    }

    @Test
    void submitThenQueryUpdatesReviewListAndSellerSummary() throws Exception {
        insertOrder(3003L, 101L, 404L, 404L, OrderStatus.COMPLETED);

        mockMvc.perform(post("/api/v1/reviews")
                        .header("Authorization", "Bearer " + token(101L))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orderId\":3003,\"rating\":5,\"content\":\"交易顺利\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.rating").value(5));

        mockMvc.perform(get("/api/v1/items/404/reviews")
                        .param("page", "1").param("pageSize", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].content").value("交易顺利"));
        mockMvc.perform(get("/api/v1/merchants/404/reputation"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.reviewCount").value(1))
                .andExpect(jsonPath("$.data.averageRating").value("5.0"));

        mockMvc.perform(get("/api/v1/merchants/404/reviews"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1));

        // 评价只新增 review，不改变订单状态。
        assertEquals(OrderStatus.COMPLETED, tradeOrderMapper.selectById(3003L).getStatus());
    }

    @Test
    void duplicateSubmissionReturns409AndKeepsOneRow() throws Exception {
        insertOrder(3004L, 101L, 505L, 505L, OrderStatus.COMPLETED);
        String request = "{\"orderId\":3004,\"rating\":4}";

        mockMvc.perform(post("/api/v1/reviews")
                        .header("Authorization", "Bearer " + token(101L))
                        .contentType(MediaType.APPLICATION_JSON).content(request))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/reviews")
                        .header("Authorization", "Bearer " + token(101L))
                        .contentType(MediaType.APPLICATION_JSON).content(request))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(409));

        assertEquals(1, reviewMapper.selectCount(new LambdaQueryWrapper<Review>()
                .eq(Review::getOrderId, 3004L)));
    }

    @Test
    void reviewDatabaseUniqueConstraintRejectsSecondRow() {
        insertReview(3999L, 303L, 101L, 202L, 5, "第一条");
        Review duplicate = review(3999L, 303L, 101L, 202L, 1, "重复");

        assertThrows(DuplicateKeyException.class, () -> reviewMapper.insert(duplicate));

        assertEquals(1, reviewMapper.selectCount(new LambdaQueryWrapper<Review>()
                .eq(Review::getOrderId, 3999L)));
    }

    @Test
    void reviewableOrdersOnlyContainOwnCompletedOrdersAndReflectSubmission() throws Exception {
        insertItem(606L, "跨域协作测试商品");
        insertOrder(3005L, 101L, 606L, 606L, OrderStatus.COMPLETED);
        insertOrder(3006L, 101L, 606L, 607L, OrderStatus.CONFIRMED);
        insertOrder(3007L, 999L, 606L, 608L, OrderStatus.COMPLETED);

        mockMvc.perform(get("/api/v1/reviews/reviewable-orders")
                        .header("Authorization", "Bearer " + token(101L)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].orderId").value("3005"))
                .andExpect(jsonPath("$.data[0].itemTitle").value("跨域协作测试商品"))
                .andExpect(jsonPath("$.data[0].coverUrl").value("/uploads/review-cover.jpg"))
                .andExpect(jsonPath("$.data[0].price").value("19.90"))
                .andExpect(jsonPath("$.data[0].reviewed").value(false));

        mockMvc.perform(post("/api/v1/reviews")
                        .header("Authorization", "Bearer " + token(101L))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orderId\":3005,\"rating\":4}"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/reviews/reviewable-orders")
                        .header("Authorization", "Bearer " + token(101L)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].reviewed").value(true))
                .andExpect(jsonPath("$.data[0].reviewId").isNotEmpty());
    }

    private void insertOrder(long id, long buyerId, long sellerId, long itemId, OrderStatus status) {
        LocalDateTime now = LocalDateTime.now();
        TradeOrder order = new TradeOrder();
        order.setId(id);
        order.setOrderNo("REVIEW-TEST-" + id);
        order.setBuyerId(buyerId);
        order.setSellerId(sellerId);
        order.setItemId(itemId);
        order.setPrice(new BigDecimal("10.00"));
        order.setStatus(status);
        order.setCompletedAt(status == OrderStatus.COMPLETED ? now : null);
        order.setCreatedAt(now);
        order.setUpdatedAt(now);
        tradeOrderMapper.insert(order);
    }

    private void insertItem(long id, String title) {
        LocalDateTime now = LocalDateTime.now();
        Item item = new Item();
        item.setId(id);
        item.setSellerId(606L);
        item.setTitle(title);
        item.setDescription("<p>用于评价入口展示</p>");
        item.setPrice(new BigDecimal("19.90"));
        item.setConditionLevel("GOOD");
        item.setStatus(ItemStatus.LOCKED.name());
        item.setViewCount(0);
        item.setCreatedAt(now);
        item.setUpdatedAt(now);
        itemMapper.insert(item);

        ItemImage image = new ItemImage();
        image.setItemId(id);
        image.setImageUrl("/uploads/review-cover.jpg");
        image.setSortOrder(0);
        image.setCreatedAt(now);
        itemImageMapper.insert(image);
    }

    private void insertUser(long id, String username, String nickname) {
        LocalDateTime now = LocalDateTime.now();
        SysUser user = new SysUser();
        user.setId(id);
        user.setUsername(username);
        user.setPasswordHash("$2a$10$abcdefghijklmnopqrstuvABCDEFGHIJKLMNOPQRSTUVWXYZ01234");
        user.setNickname(nickname);
        user.setRole("USER");
        user.setStatus("ACTIVE");
        user.setReputationScore(100);
        user.setCreatedAt(now);
        user.setUpdatedAt(now);
        userMapper.insert(user);
    }

    private void insertReview(long orderId, long itemId, long reviewerId, long sellerId, int rating, String content) {
        reviewMapper.insert(review(orderId, itemId, reviewerId, sellerId, rating, content));
    }

    private Review review(long orderId, long itemId, long reviewerId, long sellerId, int rating, String content) {
        LocalDateTime now = LocalDateTime.now();
        Review review = new Review();
        review.setOrderId(orderId);
        review.setItemId(itemId);
        review.setReviewerId(reviewerId);
        review.setSellerId(sellerId);
        review.setRating(rating);
        review.setContent(content);
        review.setCreatedAt(now);
        review.setUpdatedAt(now);
        return review;
    }
}
