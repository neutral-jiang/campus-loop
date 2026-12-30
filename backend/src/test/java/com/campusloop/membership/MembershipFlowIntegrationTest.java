package com.campusloop.membership;

import com.campusloop.common.util.TimeUtils;
import com.campusloop.membership.entity.MembershipOrder;
import com.campusloop.membership.enums.MembershipOrderStatus;
import com.campusloop.membership.mapper.MembershipOrderMapper;
import com.campusloop.security.JwtTokenService;
import com.campusloop.security.LoginUser;
import com.campusloop.support.TestSecurityConfig;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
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

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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
class MembershipFlowIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private JwtTokenService jwtTokenService;
    @Autowired
    private MembershipOrderMapper membershipOrderMapper;

    private String token(long userId, String role) {
        return jwtTokenService.generate(new LoginUser(userId, "user-" + userId, role));
    }

    private MvcResult createOrder(String token) throws Exception {
        return mockMvc.perform(post("/api/v1/membership/orders")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"planCode\":\"MONTHLY\",\"amount\":\"0.01\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.status").value("PENDING"))
                .andReturn();
    }

    private MvcResult pay(String token, String orderId, String outcome) throws Exception {
        return mockMvc.perform(post("/api/v1/membership/orders/{id}/pay", orderId)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"result\":\"" + outcome + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
    }

    private JsonNode body(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }

    @Test
    void plansPublicAndUnknownPlanRejected() throws Exception {
        mockMvc.perform(get("/api/v1/membership/plans"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].planCode").value("MONTHLY"))
                .andExpect(jsonPath("$.data[0].planName").value("月度会员"))
                .andExpect(jsonPath("$.data[0].amount").value("9.90"))
                .andExpect(jsonPath("$.data[0].durationDays").value(30));

        mockMvc.perform(post("/api/v1/membership/orders")
                        .header("Authorization", "Bearer " + token(101L, "USER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"planCode\":\"LIFETIME\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").value("会员套餐不存在"));

        mockMvc.perform(post("/api/v1/membership/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"planCode\":\"MONTHLY\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(401));
    }

    @Test
    void createOrderUsesServerPriceAndListsOwnOrders() throws Exception {
        String userToken = token(101L, "USER");
        JsonNode created = body(createOrder(userToken));
        String orderId = created.path("data").path("id").asText();

        assertEquals("9.90", created.path("data").path("amount").asText());
        assertEquals("101", created.path("data").path("userId").asText());
        assertFalse(created.path("data").path("id").isNumber(), "接口约定 ID 对外为字符串");

        mockMvc.perform(get("/api/v1/membership/orders")
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].id").value(orderId));

        mockMvc.perform(get("/api/v1/membership/orders")
                        .header("Authorization", "Bearer " + userToken)
                        .param("status", "PAID"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(0));

        mockMvc.perform(get("/api/v1/membership/orders")
                        .header("Authorization", "Bearer " + userToken)
                        .param("status", "WRONG"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("会员订单状态不合法"));
    }

    @Test
    void successfulPaymentIsIdempotentAndCountsRevenueOnce() throws Exception {
        String userToken = token(101L, "USER");
        JsonNode created = body(createOrder(userToken));
        String orderId = created.path("data").path("id").asText();

        mockMvc.perform(get("/api/v1/membership/me")
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.active").value(false));

        JsonNode first = body(pay(userToken, orderId, "SUCCESS"));
        assertEquals("PAID", first.path("data").path("status").asText());
        String validUntil = first.path("data").path("validUntil").asText();
        String paidAt = first.path("data").path("paidAt").asText();
        assertFalse(validUntil.isBlank());
        assertFalse(paidAt.isBlank());

        JsonNode second = body(pay(userToken, orderId, "SUCCESS"));
        assertEquals("PAID", second.path("data").path("status").asText());
        assertEquals(validUntil, second.path("data").path("validUntil").asText());
        assertEquals(paidAt, second.path("data").path("paidAt").asText());

        mockMvc.perform(get("/api/v1/membership/me")
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.active").value(true))
                .andExpect(jsonPath("$.data.validUntil").value(validUntil));

        String adminToken = token(900L, "ADMIN");
        mockMvc.perform(get("/api/v1/admin/analytics/overview")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.membershipRevenue").value("9.90"))
                .andExpect(jsonPath("$.data.membershipOrderCount").value(1))
                .andExpect(jsonPath("$.data.completedOrderCount").value(0))
                .andExpect(jsonPath("$.data.metricsAvailable").value(true));

        mockMvc.perform(get("/api/v1/admin/analytics/overview")
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403));

        mockMvc.perform(get("/api/v1/admin/analytics/overview"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(401));
    }

    @Test
    void failedPaymentIsTerminalAndCannotBeRetried() throws Exception {
        String userToken = token(201L, "MERCHANT");
        JsonNode created = body(createOrder(userToken));
        String orderId = created.path("data").path("id").asText();

        JsonNode failed = body(pay(userToken, orderId, "FAILED"));
        assertEquals("FAILED", failed.path("data").path("status").asText());
        assertTrue(failed.path("data").path("validUntil").isNull());

        mockMvc.perform(post("/api/v1/membership/orders/{id}/pay", orderId)
                        .header("Authorization", "Bearer " + userToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"result\":\"SUCCESS\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(409));

        mockMvc.perform(post("/api/v1/membership/orders/{id}/pay", orderId)
                        .header("Authorization", "Bearer " + userToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"result\":\"FAILED\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(409));

        mockMvc.perform(get("/api/v1/membership/me")
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.active").value(false));

        mockMvc.perform(get("/api/v1/membership/orders/{id}", orderId)
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("FAILED"));
    }

    @Test
    void pendingOrderCanBeCancelledAndThenCannotBePaid() throws Exception {
        String userToken = token(301L, "USER");
        String otherToken = token(302L, "USER");
        String orderId = body(createOrder(userToken)).path("data").path("id").asText();

        mockMvc.perform(post("/api/v1/membership/orders/{id}/cancel", orderId)
                        .header("Authorization", "Bearer " + otherToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403));

        mockMvc.perform(post("/api/v1/membership/orders/{id}/cancel", orderId)
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CANCELLED"));

        mockMvc.perform(post("/api/v1/membership/orders/{id}/cancel", orderId)
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(409));

        mockMvc.perform(post("/api/v1/membership/orders/{id}/pay", orderId)
                        .header("Authorization", "Bearer " + userToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"result\":\"SUCCESS\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(409));

        mockMvc.perform(get("/api/v1/membership/me")
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.active").value(false));
    }

    @Test
    void paidOrderCannotBeCancelled() throws Exception {
        String userToken = token(303L, "USER");
        String orderId = body(createOrder(userToken)).path("data").path("id").asText();
        pay(userToken, orderId, "SUCCESS");

        mockMvc.perform(post("/api/v1/membership/orders/{id}/cancel", orderId)
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(409));
    }

    @Test
    void secondPaidOrderExtendsFromCurrentExpiry() throws Exception {
        String userToken = token(101L, "USER");
        String firstOrderId = body(createOrder(userToken)).path("data").path("id").asText();
        JsonNode firstPaid = body(pay(userToken, firstOrderId, "SUCCESS"));
        LocalDateTime firstExpiry = LocalDateTime.parse(
                firstPaid.path("data").path("validUntil").asText(), TimeUtils.FORMATTER);

        String secondOrderId = body(createOrder(userToken)).path("data").path("id").asText();
        JsonNode secondPaid = body(pay(userToken, secondOrderId, "SUCCESS"));

        assertEquals(TimeUtils.format(firstExpiry),
                secondPaid.path("data").path("validFrom").asText());
        assertEquals(TimeUtils.format(firstExpiry.plusDays(30)),
                secondPaid.path("data").path("validUntil").asText());
    }

    @Test
    void expiredPaidOrderIsNoLongerActive() throws Exception {
        String userToken = token(101L, "USER");
        String orderId = body(createOrder(userToken)).path("data").path("id").asText();
        pay(userToken, orderId, "SUCCESS");

        MembershipOrder order = membershipOrderMapper.selectById(Long.valueOf(orderId));
        order.setStatus(MembershipOrderStatus.PAID);
        order.setValidUntil(TimeUtils.now().minusDays(1));
        membershipOrderMapper.updateById(order);

        mockMvc.perform(get("/api/v1/membership/me")
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.active").value(false))
                .andExpect(jsonPath("$.data.validUntil").exists());
    }

    @Test
    void ownerOnlyOrderAccessAndAdminCanListAll() throws Exception {
        String ownerToken = token(101L, "USER");
        String otherToken = token(102L, "USER");
        String orderId = body(createOrder(ownerToken)).path("data").path("id").asText();

        mockMvc.perform(get("/api/v1/membership/orders/{id}", orderId)
                        .header("Authorization", "Bearer " + otherToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403));

        mockMvc.perform(post("/api/v1/membership/orders/{id}/pay", orderId)
                        .header("Authorization", "Bearer " + otherToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"result\":\"SUCCESS\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403));

        String adminToken = token(900L, "ADMIN");
        mockMvc.perform(get("/api/v1/admin/membership/orders")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].id").value(orderId));

        mockMvc.perform(post("/api/v1/membership/orders")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"planCode\":\"MONTHLY\"}"))
                .andExpect(status().isForbidden());
    }
}
