package com.wallet.integration;

import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.wallet.dto.TransferRequest;
import com.wallet.exception.InsufficientBalanceException;
import com.wallet.model.Account;
import com.wallet.model.Transaction;
import com.wallet.service.AccountService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.math.BigDecimal;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Concurrency tests that require real InnoDB row locks and transaction behavior.
 */
@Epic("Electronic Wallet")
@Feature("Transfer Concurrency")
@Tag("integration")
@DisplayName("转账并发一致性集成测试")
@SpringBootTest
class AccountTransferConcurrencyIntegrationTest extends AbstractWalletIntegrationTest {

    @Autowired
    private AccountService accountService;

    @Test
    @DisplayName("并发转账时不应透支源账户且总余额保持一致")
    void concurrentTransfersNeverOverdrawSourceAccount() throws Exception {
        Wallet source = createWallet("source", "100.00");
        Wallet target = createWallet("target", "0.00");

        int workers = 10;
        AtomicInteger successes = new AtomicInteger();
        AtomicInteger insufficientFunds = new AtomicInteger();
        Queue<Throwable> unexpectedFailures = new ConcurrentLinkedQueue<>();

        runConcurrently(workers, () -> {
            try {
                accountService.transfer(transferRequest(source.account().getId(), target.account().getId(), "30.00"));
                successes.incrementAndGet();
            } catch (InsufficientBalanceException ex) {
                insufficientFunds.incrementAndGet();
            } catch (Throwable ex) {
                unexpectedFailures.add(ex);
            }
        });

        Account reloadedSource = reloadAccount(source.account().getId());
        Account reloadedTarget = reloadAccount(target.account().getId());

        assertThat(unexpectedFailures).isEmpty();
        assertThat(successes.get()).isEqualTo(3);
        assertThat(insufficientFunds.get()).isEqualTo(7);
        assertThat(reloadedSource.getBalance()).isEqualByComparingTo("10.00");
        assertThat(reloadedTarget.getBalance()).isEqualByComparingTo("90.00");
        assertThat(reloadedSource.getBalance().add(reloadedTarget.getBalance())).isEqualByComparingTo("100.00");
        assertThat(transactionMapper.selectCount(new LambdaQueryWrapper<Transaction>()))
                .isEqualTo((long) successes.get());
    }

    @Test
    @DisplayName("双向并发转账不应死锁且总余额保持一致")
    void concurrentReverseTransfersDoNotDeadlockAndPreserveTotalBalance() throws Exception {
        Wallet first = createWallet("first", "1000.00");
        Wallet second = createWallet("second", "1000.00");

        int pairs = 20;
        AtomicInteger successes = new AtomicInteger();
        Queue<Throwable> failures = new ConcurrentLinkedQueue<>();

        runConcurrently(pairs * 2, taskIndex -> {
            Long fromId = taskIndex % 2 == 0 ? first.account().getId() : second.account().getId();
            Long toId = taskIndex % 2 == 0 ? second.account().getId() : first.account().getId();
            try {
                accountService.transfer(transferRequest(fromId, toId, "1.00"));
                successes.incrementAndGet();
            } catch (Throwable ex) {
                failures.add(ex);
            }
        });

        Account reloadedFirst = reloadAccount(first.account().getId());
        Account reloadedSecond = reloadAccount(second.account().getId());

        assertThat(failures).isEmpty();
        assertThat(successes.get()).isEqualTo(pairs * 2);
        assertThat(reloadedFirst.getBalance()).isEqualByComparingTo("1000.00");
        assertThat(reloadedSecond.getBalance()).isEqualByComparingTo("1000.00");
        assertThat(reloadedFirst.getBalance().add(reloadedSecond.getBalance())).isEqualByComparingTo("2000.00");
        assertThat(transactionMapper.selectCount(new LambdaQueryWrapper<Transaction>()))
                .isEqualTo((long) pairs * 2);
    }

    private void runConcurrently(int workers, CheckedRunnable task) throws Exception {
        runConcurrently(workers, ignored -> task.run());
    }

    private void runConcurrently(int workers, IndexedCheckedRunnable task) throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(workers);
        CountDownLatch ready = new CountDownLatch(workers);
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(workers);

        for (int i = 0; i < workers; i++) {
            final int taskIndex = i;
            executor.submit(() -> {
                ready.countDown();
                try {
                    start.await();
                    task.run(taskIndex);
                } catch (Throwable ex) {
                    throw new RuntimeException(ex);
                } finally {
                    done.countDown();
                }
            });
        }

        assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
        start.countDown();
        assertThat(done.await(30, TimeUnit.SECONDS)).isTrue();
        executor.shutdownNow();
    }

    private TransferRequest transferRequest(Long fromAccountId, Long toAccountId, String amount) {
        TransferRequest request = new TransferRequest();
        request.setFromAccountId(fromAccountId);
        request.setToAccountId(toAccountId);
        request.setAmount(new BigDecimal(amount));
        return request;
    }

    @FunctionalInterface
    private interface CheckedRunnable {
        void run() throws Exception;
    }

    @FunctionalInterface
    private interface IndexedCheckedRunnable {
        void run(int taskIndex) throws Exception;
    }
}
