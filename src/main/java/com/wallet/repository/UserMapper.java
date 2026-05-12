package com.wallet.repository;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.wallet.model.User;
import org.apache.ibatis.annotations.Mapper;

/**
 * Mapper interface for User entity operations.
 */
@Mapper
public interface UserMapper extends BaseMapper<User> {
}