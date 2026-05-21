package com.wallet.security;

import com.wallet.model.User;
import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

@Epic("Electronic Wallet")
@Feature("Security")
@Tag("unit")
@Tag("security")
@DisplayName("WalletUserDetails 单元测试")
class WalletUserDetailsTest {

    @Test
    @DisplayName("from(User) 工厂方法应正确映射所有字段")
    void fromUser() {
        User user = new User();
        user.setUsername("alice");
        user.setPassword("encoded-pw");
        user.setPublicUserId("usr_public123");

        WalletUserDetails details = WalletUserDetails.from(user);

        assertEquals("alice", details.getUsername());
        assertEquals("encoded-pw", details.getPassword());
        assertEquals("usr_public123", details.getPublicUserId());
        assertEquals(1, details.getAuthorities().size());
        assertTrue(details.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_USER")));
    }

    @Test
    @DisplayName("账号状态方法应全部返回 true")
    void accountStatusMethods() {
        WalletUserDetails details = WalletUserDetails.from(new User());

        assertTrue(details.isAccountNonExpired());
        assertTrue(details.isAccountNonLocked());
        assertTrue(details.isCredentialsNonExpired());
        assertTrue(details.isEnabled());
    }
}
