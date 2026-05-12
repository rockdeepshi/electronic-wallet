package com.wallet.repository;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.wallet.model.Transaction;
import org.apache.ibatis.annotations.Mapper;

/**
 * Mapper interface for Transaction entity operations.
 */
@Mapper
public interface TransactionMapper extends BaseMapper<Transaction> {
}