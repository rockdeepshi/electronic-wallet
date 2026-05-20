package com.wallet;

import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

/**
 * Basic application context test.
 */
@Epic("Electronic Wallet")
@Feature("Application Bootstrap")
@Tag("smoke")
@DisplayName("应用启动上下文测试")
@SpringBootTest
@ActiveProfiles("test")
class WalletApplicationTests {

    @Test
    @DisplayName("Spring 应用上下文应成功启动")
    void contextLoads() {
        // Verify that the application context loads successfully
    }
}