package com.wallet.integration;

import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import io.qameta.allure.Story;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.wallet.dto.AuthResponse;
import com.wallet.dto.RegisterRequest;
import com.wallet.model.Account;
import com.wallet.model.User;
import com.wallet.service.AuthService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Registration tests that require real inserts, generated ids, unique indexes, and transactions.
 */
@Epic("Electronic Wallet")
@Feature("Authentication")
@Tag("integration")
@DisplayName("认证注册集成测试")
@SpringBootTest
class AuthRegistrationIntegrationTest extends AbstractWalletIntegrationTest {

    @Autowired
    private AuthService authService;

    @Autowired
    private PasswordEncoder encoder;

    @Test
    @Story("User registration")
    @DisplayName("注册成功后应创建用户、默认账户、哈希密码和 token")
    void registerCreatesUserDefaultAccountHashedPasswordAndToken() {
        AuthResponse response = authService.register(registerRequest("alice", "password123"));

        User user = userMapper.selectOne(new QueryWrapper<User>().eq("username", "alice"));
        Account account = accountMapper.selectOne(new LambdaQueryWrapper<Account>().eq(Account::getUserId, user.getId()));

        assertThat(response.getToken()).isNotBlank();
        assertThat(response.getType()).isEqualTo("Bearer");
        assertThat(response.getUserId()).isEqualTo(user.getId());
        assertThat(response.getPublicUserId()).isEqualTo(user.getPublicUserId());
        assertThat(user.getPublicUserId()).startsWith("usr_");
        assertThat(response.getUsername()).isEqualTo("alice");
        assertThat(user.getPassword()).isNotEqualTo("password123");
        assertThat(encoder.matches("password123", user.getPassword())).isTrue();
        assertThat(account).isNotNull();
        assertThat(account.getBalance()).isEqualByComparingTo("0.00");
        assertThat(account.getCurrency()).isEqualTo("CNY");
    }

    @Test
    @Story("Duplicate registration protection")
    @DisplayName("并发重复注册时只允许一个用户和账户创建")
    void concurrentDuplicateRegistrationLeavesOnlyOneUserAndOneAccount() throws Exception {
        int workers = 2;
        AtomicInteger successes = new AtomicInteger();
        Queue<Throwable> failures = new ConcurrentLinkedQueue<>();
        ExecutorService executor = Executors.newFixedThreadPool(workers);
        CountDownLatch ready = new CountDownLatch(workers);
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(workers);

        for (int i = 0; i < workers; i++) {
            executor.submit(() -> {
                ready.countDown();
                try {
                    start.await();
                    authService.register(registerRequest("dupe", "password123"));
                    successes.incrementAndGet();
                } catch (Throwable ex) {
                    failures.add(ex);
                } finally {
                    done.countDown();
                }
            });
        }

        assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
        start.countDown();
        assertThat(done.await(20, TimeUnit.SECONDS)).isTrue();
        executor.shutdownNow();

        User user = userMapper.selectOne(new QueryWrapper<User>().eq("username", "dupe"));

        assertThat(successes.get()).isEqualTo(1);
        assertThat(failures).hasSize(1);
        assertThat(userMapper.selectCount(new QueryWrapper<User>().eq("username", "dupe"))).isEqualTo(1L);
        assertThat(accountMapper.selectCount(new LambdaQueryWrapper<Account>().eq(Account::getUserId, user.getId())))
                .isEqualTo(1L);
    }

    private RegisterRequest registerRequest(String username, String password) {
        RegisterRequest request = new RegisterRequest();
        request.setUsername(username);
        request.setPassword(password);
        return request;
    }
}
