package com.wallet.integration;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.wallet.dto.TransactionResponse;
import com.wallet.dto.TransferRequest;
import com.wallet.exception.InsufficientBalanceException;
import com.wallet.model.Account;
import com.wallet.model.Transaction;
import com.wallet.service.AccountService;
import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import io.qameta.allure.Story;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Critical money-flow tests against real MySQL transactions and SQL mappings.
 */
@Epic("Electronic Wallet")
@Feature("Transfer")
@Tag("integration")
@DisplayName("转账资金流集成测试")
@SpringBootTest
class AccountTransferIntegrationTest extends AbstractWalletIntegrationTest {

    @Autowired
    private AccountService accountService;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    @Story("Successful transfer")
    @DisplayName("转账成功后应持久化余额、交易记录和 outbox 事件")
    void transferSuccessPersistsBalancesAndTransactionRecord() throws Exception {
        Wallet source = createWallet("alice", "1000.00");
        Wallet target = createWallet("bob", "500.00");

        TransactionResponse response = accountService.transfer(
                transferRequest(source.account().getId(), target.account().getId(), "100.00"));

        Account reloadedSource = reloadAccount(source.account().getId());
        Account reloadedTarget = reloadAccount(target.account().getId());

        assertThat(reloadedSource.getBalance()).isEqualByComparingTo("900.00");
        assertThat(reloadedTarget.getBalance()).isEqualByComparingTo("600.00");
        assertThat(reloadedSource.getBalance().add(reloadedTarget.getBalance())).isEqualByComparingTo("1500.00");

        Transaction transaction = transactionMapper.selectById(response.getId());
        assertThat(transaction).isNotNull();
        assertThat(transaction.getFromAccountId()).isEqualTo(source.account().getId());
        assertThat(transaction.getToAccountId()).isEqualTo(target.account().getId());
        assertThat(transaction.getAmount()).isEqualByComparingTo("100.00");
        assertThat(transaction.getStatus()).isEqualTo(Transaction.Status.COMPLETED.name());

        String payload = jdbcTemplate.queryForObject(
                "SELECT payload FROM outbox_event WHERE aggregate_id = ? AND event_type = ?",
                String.class,
                String.valueOf(response.getId()),
                "TRANSFER_COMPLETED");
        JsonNode event = objectMapper.readTree(payload);
        assertThat(event.get("eventId").asText()).isNotBlank();
        assertThat(event.get("transactionId").asLong()).isEqualTo(response.getId());
        assertThat(event.get("fromAccountId").asLong()).isEqualTo(source.account().getId());
        assertThat(event.get("toAccountId").asLong()).isEqualTo(target.account().getId());
        assertThat(event.get("amount").decimalValue()).isEqualByComparingTo("100.00");
        assertThat(event.get("status").asText()).isEqualTo(Transaction.Status.COMPLETED.name());
        assertThat(event.get("eventType").asText()).isEqualTo("TRANSFER_COMPLETED");
    }

    @Test
    @Story("Transactional rollback")
    @DisplayName("余额不足时应回滚已执行的账户变更并不写 outbox")
    void insufficientFundsRollsBackEarlierCreditWhenCreditRunsFirst() {
        Wallet targetWithLowerId = createWallet("receiver", "100.00");
        Wallet sourceWithHigherId = createWallet("sender", "50.00");

        assertThat(sourceWithHigherId.account().getId()).isGreaterThan(targetWithLowerId.account().getId());

        assertThatThrownBy(() -> accountService.transfer(
                transferRequest(sourceWithHigherId.account().getId(), targetWithLowerId.account().getId(), "80.00")))
                .isInstanceOf(InsufficientBalanceException.class);

        Account reloadedSource = reloadAccount(sourceWithHigherId.account().getId());
        Account reloadedTarget = reloadAccount(targetWithLowerId.account().getId());

        assertThat(reloadedSource.getBalance()).isEqualByComparingTo("50.00");
        assertThat(reloadedTarget.getBalance()).isEqualByComparingTo("100.00");
        assertThat(transactionMapper.selectCount(new LambdaQueryWrapper<Transaction>())).isZero();
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM outbox_event", Long.class)).isZero();
    }

    private TransferRequest transferRequest(Long fromAccountId, Long toAccountId, String amount) {
        TransferRequest request = new TransferRequest();
        request.setFromAccountId(fromAccountId);
        request.setToAccountId(toAccountId);
        request.setAmount(new BigDecimal(amount));
        return request;
    }
}
