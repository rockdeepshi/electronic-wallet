package com.wallet.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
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
        // Given
        when(accountMapper.selectById(1L)).thenReturn(sourceAccount);
        when(accountMapper.selectById(2L)).thenReturn(targetAccount);
        when(accountMapper.updateById(any(Account.class))).thenReturn(1);
        when(transactionMapper.insert(any(Transaction.class))).thenReturn(1);

        // When
        TransactionResponse response = accountService.transfer(transferRequest);

        // Then
        assertNotNull(response);
        assertEquals(1L, response.getFromAccountId());
        assertEquals(2L, response.getToAccountId());
        assertEquals(new BigDecimal("100.00"), response.getAmount());
        assertEquals("COMPLETED", response.getStatus());

        verify(accountMapper, times(2)).updateById(any(Account.class));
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
        // Given
        transferRequest.setAmount(new BigDecimal("2000.00")); // More than available

        // When & Then
        assertThrows(InsufficientBalanceException.class, () -> accountService.transfer(transferRequest));
    }

    @Test
    void transfer_SourceAccountNotFound_ThrowsException() {
        // Given
        when(accountMapper.selectById(1L)).thenReturn(null);

        // When & Then
        assertThrows(ResourceNotFoundException.class, () -> accountService.transfer(transferRequest));
    }

    @Test
    void transfer_TargetAccountNotFound_ThrowsException() {
        // Given
        when(accountMapper.selectById(1L)).thenReturn(sourceAccount);
        when(accountMapper.selectById(2L)).thenReturn(null);

        // When & Then
        assertThrows(ResourceNotFoundException.class, () -> accountService.transfer(transferRequest));
    }

    @Test
    void getAccountByUserId_Success() {
        // Given
        when(accountMapper.selectOne(any(QueryWrapper.class))).thenReturn(sourceAccount);

        // When
        Account result = accountService.getAccountByUserId(1L);

        // Then
        assertNotNull(result);
        assertEquals(1L, result.getUserId());
    }

    @Test
    void getAccountByUserId_NotFound_ThrowsException() {
        // Given
        when(accountMapper.selectOne(any(QueryWrapper.class))).thenReturn(null);

        // When & Then
        assertThrows(ResourceNotFoundException.class, () -> accountService.getAccountByUserId(999L));
    }
}