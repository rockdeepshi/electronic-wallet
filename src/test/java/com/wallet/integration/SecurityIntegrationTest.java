package com.wallet.integration;

import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import io.qameta.allure.Story;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.wallet.dto.RegisterRequest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Security-chain tests using real Spring Security, JWT, MySQL, and MockMvc.
 */
@Epic("Electronic Wallet")
@Feature("Security")
@Tag("integration")
@Tag("security")
@DisplayName("Spring Security 认证链路集成测试")
@SpringBootTest
@AutoConfigureMockMvc
class SecurityIntegrationTest extends AbstractWalletIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    @Story("Authentication required")
    @DisplayName("受保护接口应拒绝缺失 token 的请求")
    void protectedEndpointRejectsMissingToken() throws Exception {
        mockMvc.perform(get("/api/account/balance"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @Story("JWT authentication")
    @DisplayName("注册后返回的 token 可访问受保护余额接口")
    void registerTokenCanAccessProtectedBalanceEndpoint() throws Exception {
        String token = registerAndReturnToken("alice", "password123");

        mockMvc.perform(get("/api/account/balance")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value(0))
                .andExpect(jsonPath("$.currency").value("CNY"));
    }

    @Test
    @Story("JWT authentication")
    @DisplayName("受保护接口应拒绝非法 token")
    void protectedEndpointRejectsInvalidToken() throws Exception {
        mockMvc.perform(get("/api/account/balance")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer invalid.jwt.token"))
                .andExpect(status().isUnauthorized());
    }

    private String registerAndReturnToken(String username, String password) throws Exception {
        RegisterRequest request = new RegisterRequest();
        request.setUsername(username);
        request.setPassword(password);

        String body = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();

        JsonNode json = objectMapper.readTree(body);
        return json.get("token").asText();
    }
}
