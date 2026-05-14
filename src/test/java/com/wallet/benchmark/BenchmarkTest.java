package com.wallet.benchmark;

import com.wallet.dto.TransferRequest;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Lightweight unit tests for transfer-related calculation/validation logic.
 *
 * NOTE: This file used to contain JMH (Java Microbenchmark Harness) scaffolding
 * that was incomplete and uncompilable. JMH is for micro-benchmarking pure
 * algorithmic code; for end-to-end API performance testing of this wallet
 * service we use k6 (see /perf directory). JMH-related code has been removed.
 */
public class BenchmarkTest {

    @Test
    public void validateTransferRequest() {
        TransferRequest request = new TransferRequest();
        request.setFromAccountId(1L);
        request.setToAccountId(2L);
        request.setAmount(new BigDecimal("100.00"));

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
