package com.wallet.integration;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.wallet.dto.TransactionResponse;
import com.wallet.dto.TransferRequest;
import com.wallet.exception.InsufficientBalanceException;
import com.wallet.model.Account;
import com.wallet.model.Transaction;
import com.wallet.service.AccountService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Critical money-flow tests against real MySQL transactions and SQL mappings.
 */
@SpringBootTest
class AccountTransferIntegrationTest extends AbstractWalletIntegrationTest {

    @Autowired
    private AccountService accountService;

    @Test
    void transferSuccessPersistsBalancesAndTransactionRecord() {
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
    }

    @Test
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
    }

    private TransferRequest transferRequest(Long fromAccountId, Long toAccountId, String amount) {
        TransferRequest request = new TransferRequest();
        request.setFromAccountId(fromAccountId);
        request.setToAccountId(toAccountId);
        request.setAmount(new BigDecimal(amount));
        return request;
    }
}
