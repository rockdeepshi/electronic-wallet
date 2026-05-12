package com.wallet.repository;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.wallet.model.Account;
import org.apache.ibatis.annotations.Mapper;

/**
 * Mapper interface for Account entity operations.
 */
@Mapper
public interface AccountMapper extends BaseMapper<Account> {
}