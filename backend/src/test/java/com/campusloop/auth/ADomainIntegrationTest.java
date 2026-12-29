package com.campusloop.auth;

import com.campusloop.common.util.TimeUtils;
import com.campusloop.security.JwtTokenService;
import com.campusloop.security.LoginUser;
import com.campusloop.user.entity.SysUser;
import com.campusloop.user.mapper.UserMapper;
import com.campusloop.user.service.UserQueryService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class ADomainIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private UserMapper userMapper;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private JwtTokenService jwtTokenService;
    @Autowired
    private UserQueryService userQueryService;

    private JsonNode body(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }

    private MvcResult register(String username, String password, String nickname, String role) throws Exception {
        return mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"password\":\"" + password
                                + "\",\"nickname\":\"" + nickname + "\",\"role\":\"" + role + "\"}"))
                .andReturn();
    }

    private String registeredToken(String username, String password, String nickname, String role) throws Exception {
        assertEquals(200, register(username, password, nickname, role).getResponse().getStatus());
        MvcResult login = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
        return body(login).path("data").path("token").asText();
    }

    private SysUser ensureAdmin() {
        SysUser existing = userMapper.selectByUsernameIgnoreCase("admin_test");
        if (existing != null) {
            return existing;
        }
        LocalDateTime now = TimeUtils.now();
        SysUser admin = new SysUser();
        admin.setUsername("admin_test");
        admin.setPasswordHash(passwordEncoder.encode("Admin12345"));
        admin.setNickname("测试管理员");
        admin.setRole("ADMIN");
        admin.setStatus("ACTIVE");
        admin.setReputationScore(100);
        admin.setCreatedAt(now);
        admin.setUpdatedAt(now);
        userMapper.insert(admin);
        return admin;
    }

    private String adminToken() {
        SysUser admin = ensureAdmin();
        return jwtTokenService.generate(new LoginUser(admin.getId(), admin.getUsername(), "ADMIN"));
    }

    @Test
    void registerAndLoginValidateInputsAndStoreBcryptOnly() throws Exception {
        MvcResult registered = register("student_a1", "Campus123", "同学甲", "USER");
        assertEquals(200, registered.getResponse().getStatus());
        JsonNode created = body(registered).path("data");
        assertEquals("student_a1", created.path("username").asText());
        assertEquals("USER", created.path("role").asText());
        assertFalse(created.has("password"));
        assertFalse(created.has("passwordHash"));
        assertTrue(created.path("id").isTextual());

        SysUser stored = userMapper.selectByUsernameIgnoreCase("STUDENT_A1");
        assertNotNull(stored);
        assertNotEquals("Campus123", stored.getPasswordHash());
        assertTrue(passwordEncoder.matches("Campus123", stored.getPasswordHash()));
        assertEquals("ACTIVE", stored.getStatus());

        // 用户名重复（大小写不敏感）与非法角色/格式均为 400/409，不能写入。
        assertEquals(409, register("STUDENT_A1", "Campus123", "重复用户", "USER").getResponse().getStatus());
        assertEquals(400, register("student_badrole", "Campus123", "角色错误", "ADMIN").getResponse().getStatus());
        assertEquals(400, register("ab", "Campus123", "用户名过短", "USER").getResponse().getStatus());
        assertEquals(400, register("student_badpwd", "abcdef", "密码错误", "USER").getResponse().getStatus());

        MvcResult login = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"STUDENT_A1\",\"password\":\"Campus123\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.data.user.username").value("student_a1"))
                .andReturn();
        JsonNode loginData = body(login).path("data");
        assertFalse(loginData.path("token").asText().isBlank());
        assertTrue(loginData.path("expiresIn").asLong() > 0);

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"student_a1\",\"password\":\"Wrong123\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(401));
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"nobody_here\",\"password\":\"Campus123\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void adminMaintainsOnlyUsersAndDisablingRevokesExistingToken() throws Exception {
        String userToken = registeredToken("merchant_a2", "Merchant123", "商家甲", "MERCHANT");
        SysUser merchant = userMapper.selectByUsernameIgnoreCase("merchant_a2");
        assertNotNull(merchant);
        assertEquals("MERCHANT", merchant.getRole());
        assertEquals("商家甲", userQueryService.getBrief(merchant.getId()).nickname());
        assertTrue(userQueryService.isEnabled(merchant.getId()));

        String adminToken = adminToken();
        SysUser admin = ensureAdmin();

        mockMvc.perform(get("/api/v1/admin/users").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].role").value("MERCHANT"))
                .andExpect(jsonPath("$.data.items[0].id").isString());

        mockMvc.perform(get("/api/v1/admin/users").header("Authorization", "Bearer " + adminToken)
                        .param("keyword", "merchant_a2").param("role", "MERCHANT").param("status", "ACTIVE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1));

        mockMvc.perform(get("/api/v1/admin/users/{id}", merchant.getId()).header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.nickname").value("商家甲"));

        mockMvc.perform(get("/api/v1/admin/users/{id}", admin.getId()).header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/admin/users").header("Authorization", "Bearer " + adminToken).param("role", "ADMIN"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/v1/admin/users").header("Authorization", "Bearer " + userToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(put("/api/v1/admin/users/{id}", merchant.getId())
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nickname\":\"新商家昵称\",\"status\":\"DISABLED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.nickname").value("新商家昵称"))
                .andExpect(jsonPath("$.data.status").value("DISABLED"));
        assertFalse(userQueryService.isEnabled(merchant.getId()));

        // 停用后：旧 Token 被拦截器拒绝，登录也被拒绝。
        mockMvc.perform(get("/api/v1/membership/me").header("Authorization", "Bearer " + userToken))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"merchant_a2\",\"password\":\"Merchant123\"}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/admin/users").header("Authorization", "Bearer " + adminToken).param("status", "DISABLED"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1));

        // 重新启用后旧 Token 恢复可用（无状态 JWT，账号状态每次请求检查）。
        mockMvc.perform(put("/api/v1/admin/users/{id}", merchant.getId())
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"ACTIVE\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("ACTIVE"));
        mockMvc.perform(get("/api/v1/membership/me").header("Authorization", "Bearer " + userToken))
                .andExpect(status().isOk());

        mockMvc.perform(put("/api/v1/admin/users/{id}", merchant.getId())
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(put("/api/v1/admin/users/{id}", merchant.getId())
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"ENABLED\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void announcementLifecycleAndPermissions() throws Exception {
        String adminToken = adminToken();
        String userToken = registeredToken("student_a3", "Campus123", "同学乙", "USER");

        MvcResult createdResult = mockMvc.perform(post("/api/v1/admin/announcements")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"测试公告\",\"summary\":\"公告摘要\",\"content\":\"公告正文\",\"type\":\"ANNOUNCEMENT\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("DRAFT"))
                .andReturn();
        JsonNode created = body(createdResult).path("data");
        String id = created.path("id").asText();
        assertTrue(created.path("publishedAt").isNull());

        mockMvc.perform(get("/api/v1/announcements")).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(0));
        mockMvc.perform(get("/api/v1/announcements/{id}", id)).andExpect(status().isNotFound());

        mockMvc.perform(post("/api/v1/admin/announcements")
                        .header("Authorization", "Bearer " + userToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"越权\",\"content\":\"正文\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/admin/announcements").header("Authorization", "Bearer " + userToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/admin/announcements")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"非法类型\",\"content\":\"正文\",\"type\":\"PROMOTION\"}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/v1/admin/announcements").header("Authorization", "Bearer " + adminToken)
                        .param("status", "ARCHIVED"))
                .andExpect(status().isBadRequest());

        MvcResult publishedResult = mockMvc.perform(post("/api/v1/admin/announcements/{id}/publish", id)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PUBLISHED"))
                .andReturn();
        String publishedAt = body(publishedResult).path("data").path("publishedAt").asText();
        assertFalse(publishedAt.isBlank());

        mockMvc.perform(get("/api/v1/announcements"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].title").value("测试公告"));
        mockMvc.perform(get("/api/v1/announcements/{id}", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content").value("公告正文"));

        MvcResult updatedResult = mockMvc.perform(put("/api/v1/admin/announcements/{id}", id)
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"修改后的公告\",\"summary\":\"新摘要\",\"content\":\"新正文\",\"type\":\"NEWS\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PUBLISHED"))
                .andReturn();
        assertEquals(publishedAt, body(updatedResult).path("data").path("publishedAt").asText());
        mockMvc.perform(get("/api/v1/announcements")).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].title").value("修改后的公告"));

        mockMvc.perform(post("/api/v1/admin/announcements/{id}/publish", id)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isConflict());
        mockMvc.perform(post("/api/v1/admin/announcements/{id}/unpublish", id)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("DRAFT"));
        mockMvc.perform(get("/api/v1/announcements/{id}", id)).andExpect(status().isNotFound());
        mockMvc.perform(post("/api/v1/admin/announcements/{id}/unpublish", id)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isConflict());
        mockMvc.perform(get("/api/v1/admin/announcements").header("Authorization", "Bearer " + adminToken)
                        .param("status", "DRAFT"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1));

        // 类型筛选与重新发布。
        mockMvc.perform(post("/api/v1/admin/announcements/{id}/publish", id)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/announcements").param("type", "NEWS"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1));
        mockMvc.perform(get("/api/v1/announcements").param("type", "PROMOTION"))
                .andExpect(status().isBadRequest());
    }
}
