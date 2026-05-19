package com.wallet.integration;

import com.wallet.model.Account;
import com.wallet.model.User;
import com.wallet.repository.AccountMapper;
import com.wallet.repository.TransactionMapper;
import com.wallet.repository.UserMapper;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.math.BigDecimal;

/**
 * Shared helpers for MySQL-backed integration tests.
 */
public abstract class AbstractWalletIntegrationTest extends AbstractMySqlIntegrationTest {

    @Autowired
    protected JdbcTemplate jdbcTemplate;

    @Autowired
    protected UserMapper userMapper;

    @Autowired
    protected AccountMapper accountMapper;

    @Autowired
    protected TransactionMapper transactionMapper;

    @Autowired
    protected PasswordEncoder passwordEncoder;

    @BeforeEach
    protected void resetBusinessTables() {
        jdbcTemplate.execute("SET FOREIGN_KEY_CHECKS = 0");
        jdbcTemplate.execute("TRUNCATE TABLE processed_event");
        jdbcTemplate.execute("TRUNCATE TABLE outbox_event");
        jdbcTemplate.execute("TRUNCATE TABLE transactions");
        jdbcTemplate.execute("TRUNCATE TABLE accounts");
        jdbcTemplate.execute("TRUNCATE TABLE users");
        jdbcTemplate.execute("SET FOREIGN_KEY_CHECKS = 1");
    }

    protected Wallet createWallet(String username, String balance) {
        User user = new User();
        user.setPublicUserId("usr_test_" + username);
        user.setUsername(username);
        user.setPassword(passwordEncoder.encode("password123"));
        userMapper.insert(user);

        Account account = new Account();
        account.setUserId(user.getId());
        account.setBalance(new BigDecimal(balance));
        account.setCurrency("CNY");
        accountMapper.insert(account);

        return new Wallet(user, account);
    }

    protected Account reloadAccount(Long accountId) {
        return accountMapper.selectById(accountId);
    }

    protected static final class Wallet {
        private final User user;
        private final Account account;

        Wallet(User user, Account account) {
            this.user = user;
            this.account = account;
        }

        public User user() {
            return user;
        }

        public Account account() {
            return account;
        }
    }
}
