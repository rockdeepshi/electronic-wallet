package com.wallet.outbox;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * Consumer-side idempotency record.
 *
 * <p>Before processing a Kafka event, the consumer checks whether the
 * {@code eventId} already exists in this table. If it does, the event
 * is skipped (idempotent consumption).
 *
 * <p>Table: processed_event
 */
@Data
@TableName("processed_event")
public class ProcessedEvent {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** Unique event identifier from the outbox. */
    private String eventId;

    /** Kafka topic the event was consumed from. */
    private String topic;

    /** Kafka partition offset. */
    private Long partitionOffset;

    private LocalDateTime processedAt;
}
