package com.wallet.repository;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.wallet.model.Account;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

import java.math.BigDecimal;

/**
 * Mapper interface for Account entity operations.
 */
@Mapper
public interface AccountMapper extends BaseMapper<Account> {

    /**
     * Atomically apply a delta to an account's balance.
     *
     * <p>This single UPDATE serves both directions of a transfer:
     * <ul>
     *   <li>Debit: pass a negative delta. The {@code balance + delta >= 0} guard
     *       enforces the sufficient-funds check inside the same statement,
     *       eliminating the classic TOCTOU window between SELECT and UPDATE.</li>
     *   <li>Credit: pass a positive delta. The guard is trivially satisfied for
     *       any non-negative starting balance.</li>
     * </ul>
     *
     * <p>Concurrency model:
     * <ul>
     *   <li>InnoDB grabs a row-level X lock on the matched row when the UPDATE
     *       runs, and holds it until COMMIT/ROLLBACK (Strict 2PL). Concurrent
     *       writers targeting the same row queue up.</li>
     *   <li>Callers MUST update accounts in a stable order (e.g. ascending id)
     *       within a single transaction to prevent deadlocks when two transfers
     *       touch the same pair of accounts in opposite directions.</li>
     * </ul>
     *
     * @param id    account id
     * @param delta amount to add (negative to debit)
     * @return number of rows updated; {@code 0} means the row didn't exist or
     *         the resulting balance would be negative (insufficient funds)
     */
    @Update("UPDATE accounts SET balance = balance + #{delta}, "
            + "version = version + 1, updated_at = NOW() "
            + "WHERE id = #{id} AND balance + #{delta} >= 0")
    int updateBalance(@Param("id") Long id, @Param("delta") BigDecimal delta);
}
