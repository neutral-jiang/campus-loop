package com.campusloop.review;

import com.campusloop.order.api.OrderQueryService;
import com.campusloop.order.api.ReviewableOrder;
import com.campusloop.security.JwtTokenService;
import com.campusloop.security.LoginUser;
import com.campusloop.support.TestSecurityConfig;
import com.campusloop.review.entity.Review;
import com.campusloop.review.mapper.ReviewMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 评价模块 MockMvc 集成测试：公开信誉/列表落真实 H2；提交评价的资格校验桩订单域。
 * 订单域下单/确认/完成接口尚未就绪，真实端到端联调留待 C-02 接口就绪后补充。
 */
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
    @Autowired
    private ReviewMapper reviewMapper;

    // 订单域查询服务在集成层打桩；错误语义由单测覆盖。
    @MockBean
    private OrderQueryService orderQueryService;

    private String token(long userId, String role) {
        return jwtTokenService.generate(new LoginUser(userId, "user-" + userId, role));
    }

    @BeforeEach
    void seedReviews() {
        LocalDateTime now = LocalDateTime.now();
        Review r1 = new Review();
        r1.setOrderId(1001L);
        r1.setItemId(303L);
        r1.setReviewerId(101L);
        r1.setSellerId(202L);
        r1.setRating(5);
        r1.setContent("好评");
        r1.setCreatedAt(now);
        r1.setUpdatedAt(now);
        reviewMapper.insert(r1);

        Review r2 = new Review();
        r2.setOrderId(1002L);
        r2.setItemId(303L);
        r2.setReviewerId(102L);
        r2.setSellerId(202L);
        r2.setRating(3);
        r2.setContent("一般");
        r2.setCreatedAt(now);
        r2.setUpdatedAt(now);
        reviewMapper.insert(r2);
    }

    @Test
    void publicSummaryReturnsAverageAndCount() throws Exception {
        mockMvc.perform(get("/api/v1/reviews/sellers/202/summary"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.reviewCount").value(2))
                .andExpect(jsonPath("$.data.averageRating").value("4.0"));
    }

    @Test
    void publicSummaryForUnknownSellerIsNullAverage() throws Exception {
        mockMvc.perform(get("/api/v1/reviews/sellers/888/summary"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.reviewCount").value(0))
                .andExpect(jsonPath("$.data.averageRating").isEmpty());
    }

    @Test
    void publicListByItemReturnsSeededReviews() throws Exception {
        mockMvc.perform(get("/api/v1/reviews/items/303")
                        .param("page", "1").param("pageSize", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.total").value(2));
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
    void submitRejectsInvalidRating() throws Exception {
        String userToken = token(101L, "USER");
        mockMvc.perform(post("/api/v1/reviews")
                        .header("Authorization", "Bearer " + userToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orderId\":1001,\"rating\":6}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void submitSavesReviewWhenOrderEligible() throws Exception {
        when(orderQueryService.getReviewableOrder(eq(2001L), anyLong()))
                .thenReturn(new ReviewableOrder(2001L, 202L, 303L));

        String userToken = token(101L, "USER");
        mockMvc.perform(post("/api/v1/reviews")
                        .header("Authorization", "Bearer " + userToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orderId\":2001,\"rating\":4,\"content\":\"不错\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.rating").value(4));
    }
}
