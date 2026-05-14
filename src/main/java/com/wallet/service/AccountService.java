package com.wallet.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.wallet.dto.BalanceResponse;
import com.wallet.dto.CursorPageResponse;
import com.wallet.dto.TransferRequest;
import com.wallet.dto.TransactionResponse;
import com.wallet.exception.InsufficientBalanceException;
import com.wallet.exception.InvalidOperationException;
import com.wallet.exception.ResourceNotFoundException;
import com.wallet.model.Account;
import com.wallet.model.Transaction;
import com.wallet.repository.AccountMapper;
import com.wallet.repository.TransactionMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

/**
 * Service for account and transfer operations.
 */
@Service
public class AccountService {

    private final AccountMapper accountMapper;
    private final TransactionMapper transactionMapper;

    public AccountService(AccountMapper accountMapper, TransactionMapper transactionMapper) {
        this.accountMapper = accountMapper;
        this.transactionMapper = transactionMapper;
    }

    public BalanceResponse getBalance(Long accountId) {
        Account account = accountMapper.selectById(accountId);
        if (account == null) {
            throw new ResourceNotFoundException("Account", accountId);
        }
        return new BalanceResponse(account.getId(), account.getBalance(), account.getCurrency());
    }

    /**
     * Transfer money between two accounts.
     *
     * <p>Concurrency strategy (Plan 3 + ordered locking):
     * <ol>
     *   <li>Existence/sanity checks are done up front with plain selects
     *       (cheap, no locks held across business logic).</li>
     *   <li>Balance mutations are performed via a single atomic UPDATE per row
     *       ({@link AccountMapper#updateBalance}), which folds the
     *       sufficient-funds check into the SQL itself. This eliminates the
     *       SELECT→check→UPDATE TOCTOU window entirely.</li>
     *   <li>The two UPDATEs are issued in <b>ascending account id order</b>.
     *       This breaks the circular-wait condition, so two concurrent
     *       transfers between the same pair of accounts cannot deadlock —
     *       they serialize on the lower-id row first, then on the higher-id
     *       row.</li>
     * </ol>
     *
     * <p>Why {@code rollbackFor = Exception.class}: Spring's default only
     * rolls back on {@code RuntimeException}/{@code Error}. We want any failure
     * inside this method — including any future checked exception we might
     * add (e.g. an external risk-control call) — to roll back the transfer.
     */
    @Transactional(rollbackFor = Exception.class)
    public TransactionResponse transfer(TransferRequest request) {
        // Validate accounts are different
        if (request.getFromAccountId().equals(request.getToAccountId())) {
            throw new InvalidOperationException("Cannot transfer to the same account");
        }

        // Validate amount
        if (request.getAmount().compareTo(BigDecimal.ZERO) <= 0) {
            throw new InvalidOperationException("Transfer amount must be positive");
        }

        Long fromId = request.getFromAccountId();
        Long toId = request.getToAccountId();
        BigDecimal amount = request.getAmount();

        // Existence checks. We don't trust these reads for balance — that's
        // the atomic UPDATE's job below — but we still want fast, clean 404s
        // for non-existent accounts before we touch anything.
        Account fromAccount = accountMapper.selectById(fromId);
        if (fromAccount == null) {
            throw new ResourceNotFoundException("Source account", fromId);
        }
        Account toAccount = accountMapper.selectById(toId);
        if (toAccount == null) {
            throw new ResourceNotFoundException("Target account", toId);
        }

        // Always lock the lower id first to prevent A→B vs B→A deadlocks.
        // The order in which we apply the debit/credit is decoupled from
        // business semantics — only the lock acquisition order matters for
        // deadlock avoidance.
        if (fromId < toId) {
            debit(fromId, amount);
            credit(toId, amount);
        } else {
            credit(toId, amount);
            // If the debit fails (insufficient balance), the surrounding
            // @Transactional rolls the just-applied credit back, so the
            // counterparty does not end up with phantom funds.
            debit(fromId, amount);
        }

        // Create transaction record
        Transaction transaction = new Transaction();
        transaction.setFromAccountId(fromId);
        transaction.setToAccountId(toId);
        transaction.setAmount(amount);
        transaction.setStatus(Transaction.Status.COMPLETED.name());
        transactionMapper.insert(transaction);

        return new TransactionResponse(
                transaction.getId(),
                transaction.getFromAccountId(),
                transaction.getToAccountId(),
                transaction.getAmount(),
                transaction.getStatus(),
                transaction.getCreatedAt()
        );
    }

    /**
     * Atomically debit {@code amount} from {@code accountId}.
     * Throws {@link InsufficientBalanceException} when the in-SQL guard
     * (balance + delta >= 0) rejects the update.
     */
    private void debit(Long accountId, BigDecimal amount) {
        int rows = accountMapper.updateBalance(accountId, amount.negate());
        if (rows == 0) {
            // Either the row vanished (shouldn't happen — we just selected it
            // in the same tx) or the balance is insufficient. In practice
            // it's the latter.
            throw new InsufficientBalanceException("Insufficient balance for transfer");
        }
    }

    /**
     * Atomically credit {@code amount} to {@code accountId}. The same in-SQL
     * guard is harmless here (positive delta always passes), but we still
     * verify one row was touched to surface unexpected races (e.g. account
     * deleted between our existence check and this UPDATE).
     */
    private void credit(Long accountId, BigDecimal amount) {
        int rows = accountMapper.updateBalance(accountId, amount);
        if (rows == 0) {
            throw new ResourceNotFoundException("Target account", accountId);
        }
    }

    /** Hard cap, even if caller asks for more. Protects DB from runaway queries. */
    private static final int MAX_PAGE_SIZE = 100;

    /**
     * Fetch a page of transactions for the given account using cursor-based pagination.
     *
     * <p>The cursor is the {@code id} of the last item from the previous page
     * (sorted DESC, so newer first). On the first call pass {@code cursor = null}.
     *
     * <p>Why id-based cursor and not created_at?
     * <ul>
     *   <li>{@code id} is the primary key, monotonically increasing, perfectly indexed.</li>
     *   <li>{@code created_at} can collide within the same second, causing duplicate or
     *       skipped rows when paging.</li>
     * </ul>
     *
     * @param accountId account whose history is requested (must exist)
     * @param cursor    last id seen by client; {@code null} for the first page
     * @param size      requested page size; clamped to {@code [1, MAX_PAGE_SIZE]}
     */
    public CursorPageResponse<TransactionResponse> getTransactions(Long accountId, Long cursor, int size) {
        // Verify account exists
        if (accountMapper.selectById(accountId) == null) {
            throw new ResourceNotFoundException("Account", accountId);
        }

        // Defense in depth: even if controller validation is bypassed, never let
        // a giant LIMIT reach the DB.
        int effectiveSize = Math.max(1, Math.min(size, MAX_PAGE_SIZE));

        // Fetch one extra row to cheaply detect whether more pages exist,
        // without doing a separate COUNT(*) query.
        LambdaQueryWrapper<Transaction> wrapper = new LambdaQueryWrapper<Transaction>()
                .and(w -> w.eq(Transaction::getFromAccountId, accountId)
                        .or().eq(Transaction::getToAccountId, accountId))
                .lt(cursor != null, Transaction::getId, cursor)
                .orderByDesc(Transaction::getId)
                .last("LIMIT " + (effectiveSize + 1));

        List<Transaction> rows = transactionMapper.selectList(wrapper);

        boolean hasMore = rows.size() > effectiveSize;
        List<Transaction> pageRows = hasMore ? rows.subList(0, effectiveSize) : rows;

        List<TransactionResponse> items = pageRows.stream()
                .map(t -> new TransactionResponse(
                        t.getId(),
                        t.getFromAccountId(),
                        t.getToAccountId(),
                        t.getAmount(),
                        t.getStatus(),
                        t.getCreatedAt()))
                .toList();

        Long nextCursor = hasMore ? pageRows.get(pageRows.size() - 1).getId() : null;
        return new CursorPageResponse<>(items, nextCursor, hasMore);
    }

    public Account getAccountByUserId(Long userId) {
        Account account = accountMapper.selectOne(
                new LambdaQueryWrapper<Account>().eq(Account::getUserId, userId)
        );
        if (account == null) {
            throw new ResourceNotFoundException("Account not found for user", userId);
        }
        return account;
    }
}