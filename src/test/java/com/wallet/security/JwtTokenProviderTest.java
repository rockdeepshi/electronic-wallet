package com.wallet.security;

import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import io.qameta.allure.Story;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.*;

@Epic("Electronic Wallet")
@Feature("Security")
@Tag("unit")
@Tag("security")
@DisplayName("JWT Token Provider 单元测试")
class JwtTokenProviderTest {

    private static final String SECRET = "this-is-a-very-long-secret-key-for-hmac-sha256-algorithm-testing";

    private JwtTokenProvider tokenProvider;

    @BeforeEach
    void setUp() {
        tokenProvider = new JwtTokenProvider();
        ReflectionTestUtils.setField(tokenProvider, "jwtSecret", SECRET);
        ReflectionTestUtils.setField(tokenProvider, "jwtExpiration", 86400000L);
    }

    @Test
    @Story("Token generation and parsing")
    @DisplayName("生成的 token 应能正确解析出用户名和用户 ID")
    void generateAndParseToken() {
        String token = tokenProvider.generateToken(42L, "alice");

        assertEquals("alice", tokenProvider.getUsernameFromToken(token));
        assertEquals(42L, tokenProvider.getUserIdFromToken(token));
    }

    @Test
    @Story("Token validation")
    @DisplayName("有效 token 验证应返回 true")
    void validateToken_Valid() {
        String token = tokenProvider.generateToken(1L, "bob");

        assertTrue(tokenProvider.validateToken(token));
    }

    @Test
    @Story("Token validation")
    @DisplayName("篡改签名的 token 验证应返回 false")
    void validateToken_Tampered() {
        String token = tokenProvider.generateToken(1L, "bob");
        String tampered = token.substring(0, token.length() - 5) + "XXXXX";

        assertFalse(tokenProvider.validateToken(tampered));
    }

    @Test
    @Story("Token validation")
    @DisplayName("格式错误的 token 验证应返回 false")
    void validateToken_Malformed() {
        assertFalse(tokenProvider.validateToken("not.a.valid-token"));
    }

    @Test
    @Story("Token validation")
    @DisplayName("空字符串 token 验证应返回 false")
    void validateToken_Empty() {
        assertFalse(tokenProvider.validateToken(""));
    }

    @Test
    @Story("Token validation")
    @DisplayName("过期的 token 验证应返回 false")
    void validateToken_Expired() {
        ReflectionTestUtils.setField(tokenProvider, "jwtExpiration", -1000L);
        String token = tokenProvider.generateToken(1L, "expired");

        assertFalse(tokenProvider.validateToken(token));
    }
}
