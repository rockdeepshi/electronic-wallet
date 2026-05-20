package com.wallet.integration;

import com.wallet.dto.CursorPageResponse;
import com.wallet.dto.TransactionResponse;
import com.wallet.dto.TransferRequest;
import com.wallet.model.Transaction;
import com.wallet.service.AccountService;
import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import io.qameta.allure.Story;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.utility.DockerImageName;

import java.math.BigDecimal;
import java.util.Objects;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Redis-backed integration tests for transaction first-page cache behavior.
 */
@Epic("Electronic Wallet")
@Feature("Redis Transaction Cache")
@Tag("integration")
@Tag("redis")
@DisplayName("Redis 交易首屏缓存集成测试")
@SpringBootTest
class TransactionCacheRedisIntegrationTest extends AbstractWalletIntegrationTest {

    private static final DockerImageName REDIS_IMAGE = DockerImageName.parse("redis:7-alpine");

    @SuppressWarnings("resource")
    private static final GenericContainer<?> REDIS = new GenericContainer<>(REDIS_IMAGE)
            .withExposedPorts(6379);

    static {
        REDIS.start();
    }

    @DynamicPropertySource
    static void registerRedisProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.data.redis.host", REDIS::getHost);
        registry.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));
        registry.add("spring.data.redis.password", () -> "");
        registry.add("cache.transaction.first-page.ttl-seconds", () -> "60");
    }

    @Autowired
    private AccountService accountService;

    @Autowired
    private RedisTemplate<String, Object> redisTemplate;

    @BeforeEach
    void flushRedis() {
        Objects.requireNonNull(redisTemplate.getConnectionFactory())
                .getConnection()
                .serverCommands()
                .flushDb();
    }

    @Test
    @Story("Cache-aside read path")
    @DisplayName("首次交易列表查询应写入 Redis，后续同页查询应命中缓存")
    void firstPageQueryWritesAndReadsRedisCache() {
        Wallet source = createWallet("cache-source", "1000.00");
        Wallet target = createWallet("cache-target", "0.00");
        accountService.transfer(transferRequest(source.account().getId(), target.account().getId(), "10.00"));

        CursorPageResponse<TransactionResponse> firstPage =
                accountService.getTransactions(source.account().getId(), null, 10);

        String cacheKey = "tx:first:" + source.account().getId() + ":10";
        assertThat(redisTemplate.hasKey(cacheKey)).isTrue();
        assertThat(firstPage.getItems()).hasSize(1);

        insertCompletedTransaction(source.account().getId(), target.account().getId(), "20.00");

        CursorPageResponse<TransactionResponse> cachedPage =
                accountService.getTransactions(source.account().getId(), null, 10);

        assertThat(cachedPage.getItems()).hasSize(1);
        assertThat(cachedPage.getItems().get(0).getId()).isEqualTo(firstPage.getItems().get(0).getId());
    }

    @Test
    @Story("Cache invalidation")
    @DisplayName("转账成功后应失效双方账户的交易首屏缓存")
    void successfulTransferInvalidatesCachedFirstPagesForBothAccounts() {
        Wallet source = createWallet("invalidate-source", "1000.00");
        Wallet target = createWallet("invalidate-target", "0.00");
        accountService.transfer(transferRequest(source.account().getId(), target.account().getId(), "10.00"));

        accountService.getTransactions(source.account().getId(), null, 10);
        accountService.getTransactions(target.account().getId(), null, 10);

        String sourceKey = "tx:first:" + source.account().getId() + ":10";
        String targetKey = "tx:first:" + target.account().getId() + ":10";
        assertThat(redisTemplate.hasKey(sourceKey)).isTrue();
        assertThat(redisTemplate.hasKey(targetKey)).isTrue();

        accountService.transfer(transferRequest(source.account().getId(), target.account().getId(), "15.00"));

        assertThat(redisTemplate.hasKey(sourceKey)).isFalse();
        assertThat(redisTemplate.hasKey(targetKey)).isFalse();
    }

    private void insertCompletedTransaction(Long fromAccountId, Long toAccountId, String amount) {
        Transaction transaction = new Transaction();
        transaction.setFromAccountId(fromAccountId);
        transaction.setToAccountId(toAccountId);
        transaction.setAmount(new BigDecimal(amount));
        transaction.setStatus(Transaction.Status.COMPLETED.name());
        transactionMapper.insert(transaction);
    }

    private TransferRequest transferRequest(Long fromAccountId, Long toAccountId, String amount) {
        TransferRequest request = new TransferRequest();
        request.setFromAccountId(fromAccountId);
        request.setToAccountId(toAccountId);
        request.setAmount(new BigDecimal(amount));
        return request;
    }
}
