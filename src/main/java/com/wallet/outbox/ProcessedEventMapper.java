package com.wallet.outbox;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/**
 * MyBatis-Plus mapper for the processed_event table (consumer idempotency).
 */
@Mapper
public interface ProcessedEventMapper extends BaseMapper<ProcessedEvent> {
}
