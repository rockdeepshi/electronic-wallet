package com.wallet.integration;

import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import io.qameta.allure.Story;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import com.wallet.dto.CursorPageResponse;
import com.wallet.dto.TransactionResponse;
import com.wallet.dto.TransferRequest;
import com.wallet.service.AccountService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Cursor pagination tests against real MyBatis SQL and MySQL ordering.
 */
@Epic("Electronic Wallet")
@Feature("Transaction History")
@Tag("integration")
@DisplayName("交易历史游标分页集成测试")
@SpringBootTest
class TransactionHistoryIntegrationTest extends AbstractWalletIntegrationTest {

    @Autowired
    private AccountService accountService;

    @Test
    @Story("Cursor pagination")
    @DisplayName("游标分页应稳定返回交易记录且无重复或缺口")
    void cursorPaginationReturnsStablePagesWithoutDuplicatesOrGaps() {
        Wallet source = createWallet("source", "1000.00");
        Wallet target = createWallet("target", "0.00");

        for (int i = 0; i < 25; i++) {
            accountService.transfer(transferRequest(source.account().getId(), target.account().getId(), "1.00"));
        }

        CursorPageResponse<TransactionResponse> firstPage =
                accountService.getTransactions(source.account().getId(), null, 10);
        CursorPageResponse<TransactionResponse> secondPage =
                accountService.getTransactions(source.account().getId(), firstPage.getNextCursor(), 10);
        CursorPageResponse<TransactionResponse> thirdPage =
                accountService.getTransactions(source.account().getId(), secondPage.getNextCursor(), 10);

        assertThat(firstPage.getItems()).hasSize(10);
        assertThat(firstPage.isHasMore()).isTrue();
        assertThat(secondPage.getItems()).hasSize(10);
        assertThat(secondPage.isHasMore()).isTrue();
        assertThat(thirdPage.getItems()).hasSize(5);
        assertThat(thirdPage.isHasMore()).isFalse();
        assertThat(thirdPage.getNextCursor()).isNull();

        List<Long> ids = new ArrayList<>();
        firstPage.getItems().forEach(item -> ids.add(item.getId()));
        secondPage.getItems().forEach(item -> ids.add(item.getId()));
        thirdPage.getItems().forEach(item -> ids.add(item.getId()));

        Set<Long> uniqueIds = new HashSet<>(ids);
        assertThat(uniqueIds).hasSize(25);
        assertThat(ids).isSortedAccordingTo((left, right) -> right.compareTo(left));
    }

    private TransferRequest transferRequest(Long fromAccountId, Long toAccountId, String amount) {
        TransferRequest request = new TransferRequest();
        request.setFromAccountId(fromAccountId);
        request.setToAccountId(toAccountId);
        request.setAmount(new BigDecimal(amount));
        return request;
    }
}
