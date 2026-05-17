package com.wallet.outbox;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * Outbox event entity for the Transactional Outbox pattern.
 *
 * <p>Business data and the outbox event are written in the same MySQL local
 * transaction. Debezium monitors the binlog and publishes these events to Kafka,
 * guaranteeing at-least-once delivery without dual-write inconsistency.
 *
 * <p>Table: outbox_event
 */
@Data
@TableName("outbox_event")
public class OutboxEvent {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String eventId;

    private String aggregateType;

    private String aggregateId;

    private String eventType;

    /** JSON payload containing the full event data. */
    private String payload;

    /** PENDING / PUBLISHED */
    private String status;

    private LocalDateTime createdAt;

    private LocalDateTime publishedAt;
}
