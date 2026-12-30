package com.campusloop.item;

import com.campusloop.membership.service.MembershipService;
import com.campusloop.security.JwtTokenService;
import com.campusloop.security.LoginUser;
import com.campusloop.support.TestSecurityConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.transaction.annotation.Transactional;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 商品模块 MockMvc 集成测试：公开浏览、鉴权与越权、非法参数。
 * 真实 H2 + JWT；会员资格在测试库默认非活跃，发布链路的会员拦截由单测覆盖。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestSecurityConfig.class)
@Transactional
class ItemControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JwtTokenService jwtTokenService;
    // 会员资格由 A 域维护，集成测试聚焦商品参数校验；此处放行，会员拦截由单测覆盖。
    // 注意：mock 子接口 MembershipService 而非父接口 MembershipQueryService，
    // 否则按类型会移除同时实现两接口的 MembershipServiceImpl，导致上下文悬空。
    @MockBean
    private MembershipService membershipService;

    @org.junit.jupiter.api.BeforeEach
    void setUpMockMembership() {
        org.mockito.Mockito.when(membershipService.isActive(org.mockito.ArgumentMatchers.anyLong())).thenReturn(true);
    }

    private String token(long userId, String role) {
        return jwtTokenService.generate(new LoginUser(userId, "user-" + userId, role));
    }

    @Test
    void categoriesPubliclyAccessible() throws Exception {
        mockMvc.perform(get("/api/v1/items/categories"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));
    }

    @Test
    void publicListReturnsOnlyOkResponse() throws Exception {
        mockMvc.perform(get("/api/v1/items").param("page", "1").param("pageSize", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.items").isArray());
    }

    @Test
    void publicDetailOfMissingItemIs404() throws Exception {
        mockMvc.perform(get("/api/v1/items/999999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(404));
    }

    @Test
    void protectedEndpointRejectsAnonymous() throws Exception {
        mockMvc.perform(get("/api/v1/items/mine"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(401));
    }

    @Test
    void nonMerchantCannotAccessSellerEndpoints() throws Exception {
        String userToken = token(201L, "USER");
        mockMvc.perform(get("/api/v1/items/mine")
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403));
    }

    @Test
    void createWithInvalidPriceRejected() throws Exception {
        String merchantToken = token(202L, "MERCHANT");
        String body = "{\"categoryId\":1,\"title\":\"标题\",\"description\":\"描述\","
                + "\"price\":\"999999\",\"conditionLevel\":\"GOOD\",\"imageUrls\":[\"/uploads/a.jpg\"]}";
        mockMvc.perform(post("/api/v1/items")
                        .header("Authorization", "Bearer " + merchantToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest());
    }

    @Test
    void createWithoutImagesRejected() throws Exception {
        String merchantToken = token(203L, "MERCHANT");
        String body = "{\"categoryId\":1,\"title\":\"标题\",\"description\":\"描述\","
                + "\"price\":\"25.00\",\"conditionLevel\":\"GOOD\",\"imageUrls\":[]}";
        mockMvc.perform(post("/api/v1/items")
                        .header("Authorization", "Bearer " + merchantToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest());
    }

    @Test
    void uploadRequiresActiveMembership() throws Exception {
        org.mockito.Mockito.when(membershipService.isActive(org.mockito.ArgumentMatchers.anyLong()))
                .thenReturn(false);
        MockMultipartFile file = new MockMultipartFile("file", "cover.png", "image/png",
                new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47});
        mockMvc.perform(multipart("/api/v1/items/images")
                        .file(file)
                        .header("Authorization", "Bearer " + token(204L, "MERCHANT")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403));
    }
}
