package com.wallet.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.wallet.dto.BalanceResponse;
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
import java.util.stream.Collectors;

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

    @Transactional
    public TransactionResponse transfer(TransferRequest request) {
        // Validate accounts are different
        if (request.getFromAccountId().equals(request.getToAccountId())) {
            throw new InvalidOperationException("Cannot transfer to the same account");
        }

        // Validate amount
        if (request.getAmount().compareTo(BigDecimal.ZERO) <= 0) {
            throw new InvalidOperationException("Transfer amount must be positive");
        }

        // Get source account
        Account fromAccount = accountMapper.selectById(request.getFromAccountId());
        if (fromAccount == null) {
            throw new ResourceNotFoundException("Source account", request.getFromAccountId());
        }

        // Get target account
        Account toAccount = accountMapper.selectById(request.getToAccountId());
        if (toAccount == null) {
            throw new ResourceNotFoundException("Target account", request.getToAccountId());
        }

        // Check balance
        if (fromAccount.getBalance().compareTo(request.getAmount()) < 0) {
            throw new InsufficientBalanceException("Insufficient balance for transfer");
        }

        // Perform transfer
        fromAccount.setBalance(fromAccount.getBalance().subtract(request.getAmount()));
        toAccount.setBalance(toAccount.getBalance().add(request.getAmount()));

        accountMapper.updateById(fromAccount);
        accountMapper.updateById(toAccount);

        // Create transaction record
        Transaction transaction = new Transaction();
        transaction.setFromAccountId(request.getFromAccountId());
        transaction.setToAccountId(request.getToAccountId());
        transaction.setAmount(request.getAmount());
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

    public List<TransactionResponse> getTransactions(Long accountId) {
        // Verify account exists
        if (accountMapper.selectById(accountId) == null) {
            throw new ResourceNotFoundException("Account", accountId);
        }

        // Get transactions where account is from or to
        QueryWrapper<Transaction> wrapper = new QueryWrapper<>();
        wrapper.eq("from_account_id", accountId).or().eq("to_account_id", accountId);
        wrapper.orderByDesc("created_at");

        List<Transaction> transactions = transactionMapper.selectList(wrapper);

        return transactions.stream()
                .map(t -> new TransactionResponse(
                        t.getId(),
                        t.getFromAccountId(),
                        t.getToAccountId(),
                        t.getAmount(),
                        t.getStatus(),
                        t.getCreatedAt()
                ))
                .collect(Collectors.toList());
    }

    public Account getAccountByUserId(Long userId) {
        Account account = accountMapper.selectOne(
                new QueryWrapper<>(new Account()).eq("user_id", userId)
        );
        if (account == null) {
            throw new ResourceNotFoundException("Account not found for user", userId);
        }
        return account;
    }
}