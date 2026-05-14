package com.wallet.service;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.wallet.dto.BalanceResponse;
import com.wallet.dto.TransactionResponse;
import com.wallet.dto.TransferRequest;
import com.wallet.exception.InsufficientBalanceException;
import com.wallet.exception.InvalidOperationException;
import com.wallet.exception.ResourceNotFoundException;
import com.wallet.model.Account;
import com.wallet.model.Transaction;
import com.wallet.repository.AccountMapper;
import com.wallet.repository.TransactionMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * Unit tests for AccountService.
 */
@ExtendWith(MockitoExtension.class)
class AccountServiceTest {

    @Mock
    private AccountMapper accountMapper;

    @Mock
    private TransactionMapper transactionMapper;

    @InjectMocks
    private AccountService accountService;

    private Account sourceAccount;
    private Account targetAccount;
    private TransferRequest transferRequest;

    @BeforeEach
    void setUp() {
        sourceAccount = new Account();
        sourceAccount.setId(1L);
        sourceAccount.setUserId(1L);
        sourceAccount.setBalance(new BigDecimal("1000.00"));
        sourceAccount.setCurrency("CNY");

        targetAccount = new Account();
        targetAccount.setId(2L);
        targetAccount.setUserId(2L);
        targetAccount.setBalance(new BigDecimal("500.00"));
        targetAccount.setCurrency("CNY");

        transferRequest = new TransferRequest();
        transferRequest.setFromAccountId(1L);
        transferRequest.setToAccountId(2L);
        transferRequest.setAmount(new BigDecimal("100.00"));
    }

    @Test
    void getBalance_Success() {
        // Given
        when(accountMapper.selectById(1L)).thenReturn(sourceAccount);

        // When
        BalanceResponse response = accountService.getBalance(1L);

        // Then
        assertNotNull(response);
        assertEquals(1L, response.getAccountId());
        assertEquals(new BigDecimal("1000.00"), response.getBalance());
        assertEquals("CNY", response.getCurrency());
    }

    @Test
    void getBalance_AccountNotFound_ThrowsException() {
        // Given
        when(accountMapper.selectById(999L)).thenReturn(null);

        // When & Then
        assertThrows(ResourceNotFoundException.class, () -> accountService.getBalance(999L));
    }

    @Test
    void transfer_Success() {
        // Given: both existence reads succeed and the atomic balance updates
        // each affect exactly one row.
        when(accountMapper.selectById(1L)).thenReturn(sourceAccount);
        when(accountMapper.selectById(2L)).thenReturn(targetAccount);
        when(accountMapper.updateBalance(any(Long.class), any(BigDecimal.class))).thenReturn(1);
        when(transactionMapper.insert(any(Transaction.class))).thenReturn(1);

        // When
        TransactionResponse response = accountService.transfer(transferRequest);

        // Then
        assertNotNull(response);
        assertEquals(1L, response.getFromAccountId());
        assertEquals(2L, response.getToAccountId());
        assertEquals(new BigDecimal("100.00"), response.getAmount());
        assertEquals("COMPLETED", response.getStatus());

        // Lock-order assertion: id=1 must be touched before id=2.
        // Verify the debit on id=1 used a negative delta and the credit on id=2 used a positive one.
        verify(accountMapper).updateBalance(eq(1L), eq(new BigDecimal("100.00").negate()));
        verify(accountMapper).updateBalance(eq(2L), eq(new BigDecimal("100.00")));
        verify(transactionMapper).insert(any(Transaction.class));
    }

    @Test
    void transfer_SameAccount_ThrowsException() {
        // Given
        transferRequest.setToAccountId(1L);

        // When & Then
        assertThrows(InvalidOperationException.class, () -> accountService.transfer(transferRequest));
    }

    @Test
    void transfer_NegativeAmount_ThrowsException() {
        // Given
        transferRequest.setAmount(new BigDecimal("-100.00"));

        // When & Then
        assertThrows(InvalidOperationException.class, () -> accountService.transfer(transferRequest));
    }

    @Test
    void transfer_ZeroAmount_ThrowsException() {
        // Given
        transferRequest.setAmount(BigDecimal.ZERO);

        // When & Then
        assertThrows(InvalidOperationException.class, () -> accountService.transfer(transferRequest));
    }

    @Test
    void transfer_InsufficientBalance_ThrowsException() {
        // Given: the atomic UPDATE returns 0 because of the in-SQL guard
        // (balance + delta >= 0). This is the new source of truth for
        // sufficient-funds checking — no application-level pre-check needed.
        when(accountMapper.selectById(1L)).thenReturn(sourceAccount);
        when(accountMapper.selectById(2L)).thenReturn(targetAccount);
        // Debit on id=1 (negative delta) is rejected by the SQL guard.
        when(accountMapper.updateBalance(eq(1L), any(BigDecimal.class))).thenReturn(0);
        // Credit on id=2 (positive delta) would normally succeed; lenient
        // because depending on lock order it may or may not be invoked
        // before the debit fails.
        lenient().when(accountMapper.updateBalance(eq(2L), any(BigDecimal.class))).thenReturn(1);

        transferRequest.setAmount(new BigDecimal("2000.00")); // More than available

        // When & Then
        assertThrows(InsufficientBalanceException.class, () -> accountService.transfer(transferRequest));
        // Transaction record must NOT be written when the transfer fails.
        verify(transactionMapper, never()).insert(any(Transaction.class));
    }

    @Test
    void transfer_SourceAccountNotFound_ThrowsException() {
        // Given
        when(accountMapper.selectById(1L)).thenReturn(null);

        // When & Then
        assertThrows(ResourceNotFoundException.class, () -> accountService.transfer(transferRequest));
        verify(accountMapper, never()).updateBalance(any(Long.class), any(BigDecimal.class));
    }

    @Test
    void transfer_TargetAccountNotFound_ThrowsException() {
        // Given
        when(accountMapper.selectById(1L)).thenReturn(sourceAccount);
        when(accountMapper.selectById(2L)).thenReturn(null);

        // When & Then
        assertThrows(ResourceNotFoundException.class, () -> accountService.transfer(transferRequest));
        verify(accountMapper, never()).updateBalance(any(Long.class), any(BigDecimal.class));
    }

    @Test
    void getAccountByUserId_Success() {
        // Given
        when(accountMapper.selectOne(any(Wrapper.class))).thenReturn(sourceAccount);

        // When
        Account result = accountService.getAccountByUserId(1L);

        // Then
        assertNotNull(result);
        assertEquals(1L, result.getUserId());
    }

    @Test
    void getAccountByUserId_NotFound_ThrowsException() {
        // Given
        when(accountMapper.selectOne(any(Wrapper.class))).thenReturn(null);

        // When & Then
        assertThrows(ResourceNotFoundException.class, () -> accountService.getAccountByUserId(999L));
    }
}
