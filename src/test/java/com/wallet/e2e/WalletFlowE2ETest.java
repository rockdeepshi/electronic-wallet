package com.wallet.e2e;

import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import io.qameta.allure.Story;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.wallet.dto.LoginRequest;
import com.wallet.dto.RegisterRequest;
import com.wallet.dto.TransferRequest;
import com.wallet.integration.AbstractWalletIntegrationTest;
import com.wallet.model.Account;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * End-to-end smoke test through the real HTTP stack, security filters, service layer, and MySQL.
 */
@Epic("Electronic Wallet")
@Feature("Wallet E2E Flow")
@Tag("e2e")
@DisplayName("钱包 HTTP 端到端流程测试")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class WalletFlowE2ETest extends AbstractWalletIntegrationTest {

    @Autowired
    private TestRestTemplate restTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    @Story("Happy path")
    @DisplayName("用户可通过真实 HTTP 完成注册、登录、转账、查询余额和交易记录")
    void userCanRegisterLoginTransferAndReadBalanceAndTransactionsOverHttp() throws Exception {
        JsonNode aliceRegistration = register("alice", "password123");
        JsonNode bobRegistration = register("bob", "password123");

        Account aliceAccount = findAccount(aliceRegistration.get("userId").asLong());
        Account bobAccount = findAccount(bobRegistration.get("userId").asLong());
        accountMapper.updateBalance(aliceAccount.getId(), new BigDecimal("200.00"));

        String aliceToken = loginAndReturnToken("alice", "password123");
        String bobToken = loginAndReturnToken("bob", "password123");

        TransferRequest transfer = new TransferRequest();
        transfer.setFromAccountId(aliceAccount.getId());
        transfer.setToAccountId(bobAccount.getId());
        transfer.setAmount(new BigDecimal("75.00"));

        ResponseEntity<String> transferResponse = restTemplate.exchange(
                "/api/transfer",
                HttpMethod.POST,
                jsonEntity(transfer, aliceToken),
                String.class);

        assertThat(transferResponse.getStatusCode()).isEqualTo(HttpStatus.OK);
        JsonNode transferJson = objectMapper.readTree(transferResponse.getBody());
        assertThat(transferJson.get("fromAccountId").asLong()).isEqualTo(aliceAccount.getId());
        assertThat(transferJson.get("toAccountId").asLong()).isEqualTo(bobAccount.getId());
        assertThat(transferJson.get("amount").decimalValue()).isEqualByComparingTo("75.00");

        JsonNode aliceBalance = getJson("/api/account/balance", aliceToken);
        JsonNode bobBalance = getJson("/api/account/balance", bobToken);
        JsonNode aliceTransactions = getJson("/api/account/transactions?size=10", aliceToken);

        assertThat(aliceBalance.get("balance").decimalValue()).isEqualByComparingTo("125.00");
        assertThat(bobBalance.get("balance").decimalValue()).isEqualByComparingTo("75.00");
        assertThat(aliceTransactions.get("items")).hasSize(1);
        assertThat(aliceTransactions.get("items").get(0).get("id").asLong()).isEqualTo(transferJson.get("id").asLong());
        assertThat(aliceTransactions.get("hasMore").asBoolean()).isFalse();

        String outboxPayload = jdbcTemplate.queryForObject(
                "SELECT payload FROM outbox_event WHERE aggregate_id = ? AND event_type = ?",
                String.class,
                transferJson.get("id").asText(),
                "TRANSFER_COMPLETED");
        JsonNode outboxEvent = objectMapper.readTree(outboxPayload);
        assertThat(outboxEvent.get("eventId").asText()).isNotBlank();
        assertThat(outboxEvent.get("transactionId").asLong()).isEqualTo(transferJson.get("id").asLong());
        assertThat(outboxEvent.get("fromAccountId").asLong()).isEqualTo(aliceAccount.getId());
        assertThat(outboxEvent.get("toAccountId").asLong()).isEqualTo(bobAccount.getId());
        assertThat(outboxEvent.get("eventType").asText()).isEqualTo("TRANSFER_COMPLETED");
    }

    @Test
    @Story("Authentication required")
    @DisplayName("受保护 HTTP 接口应拒绝匿名用户")
    void protectedHttpEndpointRejectsAnonymousUser() {
        ResponseEntity<String> response = restTemplate.getForEntity("/api/account/balance", String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    private JsonNode register(String username, String password) throws Exception {
        RegisterRequest request = new RegisterRequest();
        request.setUsername(username);
        request.setPassword(password);

        ResponseEntity<String> response = restTemplate.postForEntity("/api/auth/register", jsonEntity(request), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        return objectMapper.readTree(response.getBody());
    }

    private String loginAndReturnToken(String username, String password) throws Exception {
        LoginRequest request = new LoginRequest();
        request.setUsername(username);
        request.setPassword(password);

        ResponseEntity<String> response = restTemplate.postForEntity("/api/auth/login", jsonEntity(request), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        return objectMapper.readTree(response.getBody()).get("token").asText();
    }

    private JsonNode getJson(String url, String token) throws Exception {
        ResponseEntity<String> response = restTemplate.exchange(url, HttpMethod.GET, jsonEntity(null, token), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        return objectMapper.readTree(response.getBody());
    }

    private Account findAccount(Long userId) {
        return accountMapper.selectOne(new LambdaQueryWrapper<Account>().eq(Account::getUserId, userId));
    }

    private HttpEntity<Object> jsonEntity(Object body) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        return new HttpEntity<>(body, headers);
    }

    private HttpEntity<Object> jsonEntity(Object body, String token) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.setBearerAuth(token);
        return new HttpEntity<>(body, headers);
    }
}
