package com.wallet.outbox;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/**
 * MyBatis-Plus mapper for the outbox_event table.
 */
@Mapper
public interface OutboxEventMapper extends BaseMapper<OutboxEvent> {
}
