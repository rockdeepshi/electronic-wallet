package com.wallet.service;

import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.wallet.cache.TransactionFirstPageCache;
import com.wallet.dto.BalanceResponse;
import com.wallet.dto.CursorPageResponse;
import com.wallet.dto.TransactionResponse;
import com.wallet.dto.TransferRequest;
import com.wallet.event.TransferCompletedEvent;
import com.wallet.exception.InsufficientBalanceException;
import com.wallet.exception.InvalidOperationException;
import com.wallet.exception.ResourceNotFoundException;
import com.wallet.model.Account;
import com.wallet.model.Transaction;
import com.wallet.outbox.OutboxEvent;
import com.wallet.outbox.OutboxEventMapper;
import com.wallet.repository.AccountMapper;
import com.wallet.repository.TransactionMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * Unit tests for AccountService.
 */
@Epic("Electronic Wallet")
@Feature("Account Service")
@Tag("unit")
@DisplayName("账户服务单元测试")
@ExtendWith(MockitoExtension.class)
class AccountServiceTest {

    @Mock
    private AccountMapper accountMapper;

    @Mock
    private TransactionMapper transactionMapper;

    @Mock
    private TransactionFirstPageCache firstPageCache;

    @Mock
    private OutboxEventMapper outboxEventMapper;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    private final ObjectMapper objectMapper = new ObjectMapper();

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

        accountService = new AccountService(
                accountMapper,
                transactionMapper,
                firstPageCache,
                outboxEventMapper,
                eventPublisher,
                objectMapper);
    }

    @Test
    @DisplayName("查询余额成功时应返回账户余额和币种")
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
    @DisplayName("查询不存在账户余额时应抛出资源不存在异常")
    void getBalance_AccountNotFound_ThrowsException() {
        // Given
        when(accountMapper.selectById(999L)).thenReturn(null);

        // When & Then
        assertThrows(ResourceNotFoundException.class, () -> accountService.getBalance(999L));
    }

    @Test
    @DisplayName("转账成功时应更新双方余额并写入交易记录")
    void transfer_Success() {
        // Given: both existence reads succeed and the atomic balance updates
        // each affect exactly one row.
        when(accountMapper.selectById(1L)).thenReturn(sourceAccount);
        when(accountMapper.selectById(2L)).thenReturn(targetAccount);
        when(accountMapper.updateBalance(any(Long.class), any(BigDecimal.class))).thenReturn(1);
        stubTransactionInsert(100L);

        // When
        TransactionResponse response = accountService.transfer(transferRequest);

        // Then
        assertNotNull(response);
        assertEquals(1L, response.getFromAccountId());
        assertEquals(2L, response.getToAccountId());
        assertEquals(new BigDecimal("100.00"), response.getAmount());
        assertEquals("COMPLETED", response.getStatus());

        // Lock-order assertion: id=1 must be touched before id=2.
        InOrder inOrder = inOrder(accountMapper);
        inOrder.verify(accountMapper).updateBalance(1L, new BigDecimal("100.00").negate());
        inOrder.verify(accountMapper).updateBalance(2L, new BigDecimal("100.00"));
        verify(transactionMapper).insert(any(Transaction.class));
    }

    @Test
    @DisplayName("转账成功时应写入 outbox 并发布提交后事件")
    void transfer_Success_WritesOutboxEventAndPublishesAfterCommitEvent() throws Exception {
        // Given
        when(accountMapper.selectById(1L)).thenReturn(sourceAccount);
        when(accountMapper.selectById(2L)).thenReturn(targetAccount);
        when(accountMapper.updateBalance(any(Long.class), any(BigDecimal.class))).thenReturn(1);
        stubTransactionInsert(100L);

        // When
        accountService.transfer(transferRequest);

        // Then
        ArgumentCaptor<OutboxEvent> outboxCaptor = ArgumentCaptor.forClass(OutboxEvent.class);
        verify(outboxEventMapper).insert(outboxCaptor.capture());
        OutboxEvent outboxEvent = outboxCaptor.getValue();
        assertNotNull(outboxEvent.getEventId());
        assertEquals("TRANSFER", outboxEvent.getAggregateType());
        assertEquals("100", outboxEvent.getAggregateId());
        assertEquals("TRANSFER_COMPLETED", outboxEvent.getEventType());
        assertEquals("PENDING", outboxEvent.getStatus());
        assertNotNull(outboxEvent.getCreatedAt());

        JsonNode payload = objectMapper.readTree(outboxEvent.getPayload());
        assertEquals(outboxEvent.getEventId(), payload.get("eventId").asText());
        assertEquals(100L, payload.get("transactionId").asLong());
        assertEquals(1L, payload.get("fromAccountId").asLong());
        assertEquals(2L, payload.get("toAccountId").asLong());
        assertEquals(0, payload.get("amount").decimalValue().compareTo(new BigDecimal("100.00")));
        assertEquals("COMPLETED", payload.get("status").asText());
        assertEquals("TRANSFER_COMPLETED", payload.get("eventType").asText());

        ArgumentCaptor<Object> eventCaptor = ArgumentCaptor.forClass(Object.class);
        verify(eventPublisher).publishEvent(eventCaptor.capture());
        assertInstanceOf(TransferCompletedEvent.class, eventCaptor.getValue());
        TransferCompletedEvent event = (TransferCompletedEvent) eventCaptor.getValue();
        assertNull(event.getEventId());
        assertEquals(100L, event.getTransactionId());
        assertEquals(1L, event.getFromAccountId());
        assertEquals(2L, event.getToAccountId());
        assertEquals(new BigDecimal("100.00"), event.getAmount());
        assertEquals("COMPLETED", event.getStatus());
        assertEquals("TRANSFER_COMPLETED", event.getEventType());
    }

    @Test
    @DisplayName("outbox 写入失败时应传播异常且不发布 Spring 事件")
    void transfer_OutboxWriteFailure_PropagatesAndDoesNotPublishSpringEvent() {
        // Given
        when(accountMapper.selectById(1L)).thenReturn(sourceAccount);
        when(accountMapper.selectById(2L)).thenReturn(targetAccount);
        when(accountMapper.updateBalance(any(Long.class), any(BigDecimal.class))).thenReturn(1);
        stubTransactionInsert(100L);
        doThrow(new RuntimeException("outbox unavailable"))
                .when(outboxEventMapper).insert(any(OutboxEvent.class));

        // When & Then
        assertThrows(RuntimeException.class, () -> accountService.transfer(transferRequest));
        verify(eventPublisher, never()).publishEvent(any(Object.class));
    }

    @Test
    @DisplayName("反向账户 ID 转账时应优先锁定较小账户 ID")
    void transfer_ReverseIds_SuccessLocksLowerIdFirst() {
        // Given
        transferRequest.setFromAccountId(2L);
        transferRequest.setToAccountId(1L);
        when(accountMapper.selectById(2L)).thenReturn(targetAccount);
        when(accountMapper.selectById(1L)).thenReturn(sourceAccount);
        when(accountMapper.updateBalance(any(Long.class), any(BigDecimal.class))).thenReturn(1);
        stubTransactionInsert(101L);

        // When
        TransactionResponse response = accountService.transfer(transferRequest);

        // Then
        assertNotNull(response);
        assertEquals(2L, response.getFromAccountId());
        assertEquals(1L, response.getToAccountId());

        // Even for a 2 -> 1 transfer, the lower id=1 is credited before id=2 is debited.
        InOrder inOrder = inOrder(accountMapper);
        inOrder.verify(accountMapper).updateBalance(1L, new BigDecimal("100.00"));
        inOrder.verify(accountMapper).updateBalance(2L, new BigDecimal("100.00").negate());
        verify(transactionMapper).insert(any(Transaction.class));
    }

    @Test
    @DisplayName("同账户转账时应抛出非法操作异常")
    void transfer_SameAccount_ThrowsException() {
        // Given
        transferRequest.setToAccountId(1L);

        // When & Then
        assertThrows(InvalidOperationException.class, () -> accountService.transfer(transferRequest));
    }

    @Test
    @DisplayName("负数金额转账时应抛出非法操作异常")
    void transfer_NegativeAmount_ThrowsException() {
        // Given
        transferRequest.setAmount(new BigDecimal("-100.00"));

        // When & Then
        assertThrows(InvalidOperationException.class, () -> accountService.transfer(transferRequest));
    }

    @Test
    @DisplayName("零金额转账时应抛出非法操作异常")
    void transfer_ZeroAmount_ThrowsException() {
        // Given
        transferRequest.setAmount(BigDecimal.ZERO);

        // When & Then
        assertThrows(InvalidOperationException.class, () -> accountService.transfer(transferRequest));
    }

    @Test
    @DisplayName("余额不足时应抛出余额不足异常且不写交易和 outbox")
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
        // Transaction record and notification event must NOT be written when the transfer fails.
        verify(transactionMapper, never()).insert(any(Transaction.class));
        verify(outboxEventMapper, never()).insert(any(OutboxEvent.class));
        verify(eventPublisher, never()).publishEvent(any(Object.class));
    }

    @Test
    @DisplayName("源账户不存在时应抛出资源不存在异常")
    void transfer_SourceAccountNotFound_ThrowsException() {
        // Given
        when(accountMapper.selectById(1L)).thenReturn(null);

        // When & Then
        assertThrows(ResourceNotFoundException.class, () -> accountService.transfer(transferRequest));
        verify(accountMapper, never()).updateBalance(any(Long.class), any(BigDecimal.class));
    }

    @Test
    @DisplayName("目标账户不存在时应抛出资源不存在异常")
    void transfer_TargetAccountNotFound_ThrowsException() {
        // Given
        when(accountMapper.selectById(1L)).thenReturn(sourceAccount);
        when(accountMapper.selectById(2L)).thenReturn(null);

        // When & Then
        assertThrows(ResourceNotFoundException.class, () -> accountService.transfer(transferRequest));
        verify(accountMapper, never()).updateBalance(any(Long.class), any(BigDecimal.class));
    }

    @Test
    @DisplayName("交易记录超过页大小时应返回下一页游标")
    void getTransactions_ReturnsPageWithNextCursorWhenMoreRowsExist() {
        // Given
        when(accountMapper.selectById(1L)).thenReturn(sourceAccount);
        when(transactionMapper.selectList(org.mockito.ArgumentMatchers.<Wrapper<Transaction>>any())).thenReturn(List.of(
                transaction(30L), transaction(20L), transaction(10L)));

        // When
        CursorPageResponse<TransactionResponse> page = accountService.getTransactions(1L, null, 2);

        // Then
        assertTrue(page.isHasMore());
        assertEquals(2, page.getItems().size());
        assertEquals(20L, page.getNextCursor());
        assertEquals(30L, page.getItems().get(0).getId());
        assertEquals(20L, page.getItems().get(1).getId());
        verify(firstPageCache).get(1L, 2);
        verify(firstPageCache).put(eq(1L), eq(2), same(page));
    }

    @Test
    @DisplayName("交易首屏缓存命中时应跳过数据库查询并返回缓存页")
    void getTransactions_FirstPageCacheHit_SkipsDbQueryAndReturnsCachedPage() {
        // Given
        when(accountMapper.selectById(1L)).thenReturn(sourceAccount);
        CursorPageResponse<TransactionResponse> cachedPage = new CursorPageResponse<>(
                List.of(new TransactionResponse(30L, 1L, 2L, new BigDecimal("10.00"), "COMPLETED", null)),
                null,
                false);
        when(firstPageCache.get(1L, 2)).thenReturn(cachedPage);

        // When
        CursorPageResponse<TransactionResponse> page = accountService.getTransactions(1L, null, 2);

        // Then
        assertSame(cachedPage, page);
        verify(transactionMapper, never()).selectList(org.mockito.ArgumentMatchers.<Wrapper<Transaction>>any());
        verify(firstPageCache, never()).put(any(Long.class), anyInt(), any());
    }

    @Test
    @DisplayName("交易记录最后一页应不返回下一页游标")
    void getTransactions_ReturnsLastPageWithoutNextCursor() {
        // Given
        when(accountMapper.selectById(1L)).thenReturn(sourceAccount);
        when(transactionMapper.selectList(org.mockito.ArgumentMatchers.<Wrapper<Transaction>>any())).thenReturn(List.of(
                transaction(20L), transaction(10L)));

        // When
        CursorPageResponse<TransactionResponse> page = accountService.getTransactions(1L, 30L, 2);

        // Then
        assertFalse(page.isHasMore());
        assertEquals(2, page.getItems().size());
        assertNull(page.getNextCursor());
        verify(firstPageCache, never()).get(any(Long.class), anyInt());
        verify(firstPageCache, never()).put(any(Long.class), anyInt(), any());
    }

    @Test
    @DisplayName("查询不存在账户交易记录时应抛出资源不存在异常")
    void getTransactions_AccountNotFound_ThrowsException() {
        // Given
        when(accountMapper.selectById(999L)).thenReturn(null);

        // When & Then
        assertThrows(ResourceNotFoundException.class, () -> accountService.getTransactions(999L, null, 20));
        verify(transactionMapper, never()).selectList(org.mockito.ArgumentMatchers.<Wrapper<Transaction>>any());
    }

    @Test
    @DisplayName("按用户 ID 查询账户成功时应返回账户")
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
    @DisplayName("按用户 ID 未找到账户时应抛出资源不存在异常")
    void getAccountByUserId_NotFound_ThrowsException() {
        // Given
        when(accountMapper.selectOne(any(Wrapper.class))).thenReturn(null);

        // When & Then
        assertThrows(ResourceNotFoundException.class, () -> accountService.getAccountByUserId(999L));
    }

    private void stubTransactionInsert(Long transactionId) {
        when(transactionMapper.insert(any(Transaction.class))).thenAnswer(invocation -> {
            Transaction transaction = invocation.getArgument(0);
            transaction.setId(transactionId);
            return 1;
        });
    }

    private Transaction transaction(Long id) {
        Transaction transaction = new Transaction();
        transaction.setId(id);
        transaction.setFromAccountId(1L);
        transaction.setToAccountId(2L);
        transaction.setAmount(new BigDecimal("10.00"));
        transaction.setStatus(Transaction.Status.COMPLETED.name());
        return transaction;
    }
}
