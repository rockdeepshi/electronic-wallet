package com.wallet.controller;

import com.wallet.dto.BalanceResponse;
import com.wallet.dto.CursorPageResponse;
import com.wallet.dto.TransactionResponse;
import com.wallet.dto.TransferRequest;
import com.wallet.model.User;
import com.wallet.service.AccountService;
import com.wallet.service.AuthService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST controller for account and transfer endpoints.
 */
@RestController
@RequestMapping("/api")
@Validated
public class AccountController {

    private final AccountService accountService;
    private final AuthService authService;

    public AccountController(AccountService accountService, AuthService authService) {
        this.accountService = accountService;
        this.authService = authService;
    }

    @GetMapping("/account/balance")
    public ResponseEntity<BalanceResponse> getBalance(@AuthenticationPrincipal UserDetails principal) {
        User user = authService.findByUsername(principal.getUsername());
        com.wallet.model.Account account = accountService.getAccountByUserId(user.getId());
        BalanceResponse response = accountService.getBalance(account.getId());
        return ResponseEntity.ok(response);
    }

    /**
     * Cursor-paginated transaction history.
     *
     * <p>First call: {@code GET /api/account/transactions?size=20}<br>
     * Subsequent: {@code GET /api/account/transactions?cursor=<nextCursor>&size=20}
     *
     * @param cursor id of the last transaction from the previous page; omit on first call
     * @param size   page size; must be in {@code [1, 100]}
     */
    @GetMapping("/account/transactions")
    public ResponseEntity<CursorPageResponse<TransactionResponse>> getTransactions(
            @AuthenticationPrincipal UserDetails principal,
            @RequestParam(required = false) @Positive(message = "cursor must be positive") Long cursor,
            @RequestParam(defaultValue = "20")
                @Min(value = 1, message = "size must be >= 1")
                @Max(value = 100, message = "size must be <= 100") int size) {
        User user = authService.findByUsername(principal.getUsername());
        com.wallet.model.Account account = accountService.getAccountByUserId(user.getId());
        CursorPageResponse<TransactionResponse> page = accountService.getTransactions(account.getId(), cursor, size);
        return ResponseEntity.ok(page);
    }

    @PostMapping("/transfer")
    public ResponseEntity<TransactionResponse> transfer(
            @AuthenticationPrincipal UserDetails principal,
            @Valid @RequestBody TransferRequest request) {
        User user = authService.findByUsername(principal.getUsername());
        com.wallet.model.Account userAccount = accountService.getAccountByUserId(user.getId());

        // Set from account ID from user's account
        request.setFromAccountId(userAccount.getId());

        TransactionResponse response = accountService.transfer(request);
        return ResponseEntity.ok(response);
    }
}
