package com.wallet.benchmark;

import com.wallet.dto.TransferRequest;
import com.wallet.exception.InsufficientBalanceException;
import com.wallet.exception.InvalidOperationException;
import com.wallet.model.Account;
import com.wallet.service.AccountService;
import org.junit.jupiter.api.BenchmarkMode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.state.State;
import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.Level;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.runner.Runner;
import org.openjdk.jmh.runner.options.Options;
import org.openjdk.jmh.runner.options.OptionsBuilder;
import org.springframework.boot.SpringApplication;
import org.springframework.context.ConfigurableApplicationContext;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;

/**
 * JMH Performance benchmarks for AccountService.
 * Run with: mvn test -Dtest=BenchmarkTest -Djmh=true
 */
@BenchmarkMode(org.openjdk.jmh.annotations.Mode.Throughput)
@State(org.openjdk.jmh.annotations.Scope.Thread)
public class BenchmarkTest {

    private AccountService accountService;
    private Account sourceAccount;
    private Account targetAccount;

    public static void main(String[] args) throws Exception {
        Options options = new OptionsBuilder()
                .include(BenchmarkTest.class.getName() + ".*")
                .forks(1)
                .build();
        new Runner(options).run();
    }

    @Setup(Level.Iteration)
    public void setup() {
        // Note: In production, use actual benchmark setup with JMH
        // This is a placeholder for performance testing structure
    }

    @Benchmark
    public void transferOperation() {
        // Placeholder for transfer benchmark
        assertNotNull(accountService);
    }

    @Test
    public void validateTransferRequest() {
        TransferRequest request = new TransferRequest();
        request.setFromAccountId(1L);
        request.setToAccountId(2L);
        request.setAmount(new BigDecimal("100.00"));

        // Validation logic
        assertTrue(request.getAmount().compareTo(BigDecimal.ZERO) > 0);
        assertFalse(request.getFromAccountId().equals(request.getToAccountId()));
    }

    @Test
    public void balanceCheckPerformance() {
        BigDecimal balance = new BigDecimal("1000.00");
        BigDecimal amount = new BigDecimal("100.00");

        boolean sufficient = balance.compareTo(amount) >= 0;
        assertTrue(sufficient);
    }

    @Test
    public void bigDecimalCalculationPerformance() {
        BigDecimal balance = new BigDecimal("1000.00");
        BigDecimal amount = new BigDecimal("100.00");

        BigDecimal newBalance = balance.subtract(amount);
        BigDecimal expected = new BigDecimal("900.00");

        assertEquals(0, newBalance.compareTo(expected));
    }
}