package com.wallet.controller;

import com.wallet.dto.BalanceResponse;
import com.wallet.dto.TransactionResponse;
import com.wallet.dto.TransferRequest;
import com.wallet.model.User;
import com.wallet.service.AccountService;
import com.wallet.service.AuthService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * REST controller for account and transfer endpoints.
 */
@RestController
@RequestMapping("/api")
public class AccountController {

    private final AccountService accountService;
    private final AuthService authService;

    public AccountController(AccountService accountService, AuthService authService) {
        this.accountService = accountService;
        this.authService = authService;
    }

    @GetMapping("/account/balance")
    public ResponseEntity<BalanceResponse> getBalance(@AuthenticationPrincipal User user) {
        com.wallet.model.Account account = accountService.getAccountByUserId(user.getId());
        BalanceResponse response = accountService.getBalance(account.getId());
        return ResponseEntity.ok(response);
    }

    @GetMapping("/account/transactions")
    public ResponseEntity<List<TransactionResponse>> getTransactions(@AuthenticationPrincipal User user) {
        com.wallet.model.Account account = accountService.getAccountByUserId(user.getId());
        List<TransactionResponse> transactions = accountService.getTransactions(account.getId());
        return ResponseEntity.ok(transactions);
    }

    @PostMapping("/transfer")
    public ResponseEntity<TransactionResponse> transfer(
            @AuthenticationPrincipal User user,
            @Valid @RequestBody TransferRequest request) {
        // Get user's account
        com.wallet.model.Account userAccount = accountService.getAccountByUserId(user.getId());

        // Set from account ID from user's account
        request.setFromAccountId(userAccount.getId());

        TransactionResponse response = accountService.transfer(request);
        return ResponseEntity.ok(response);
    }
}