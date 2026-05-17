-- Outbox event table for the Transactional Outbox pattern.
-- Business data and outbox events are written in the same MySQL local transaction.
-- Debezium monitors binlog and publishes these events to Kafka.

CREATE TABLE outbox_event (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    event_id VARCHAR(64) NOT NULL,
    aggregate_type VARCHAR(64) NOT NULL,
    aggregate_id VARCHAR(64) NOT NULL,
    event_type VARCHAR(128) NOT NULL,
    payload TEXT NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    published_at TIMESTAMP NULL,
    CONSTRAINT uk_outbox_event_id UNIQUE (event_id)
);

CREATE INDEX idx_outbox_aggregate ON outbox_event(aggregate_type, aggregate_id);
CREATE INDEX idx_outbox_status ON outbox_event(status);

-- Consumer-side idempotency table.
-- Before processing a Kafka event, the consumer checks whether eventId
-- already exists. If so, the event is skipped.

CREATE TABLE processed_event (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    event_id VARCHAR(64) NOT NULL,
    topic VARCHAR(255) NOT NULL,
    partition_offset BIGINT,
    processed_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_processed_event_id UNIQUE (event_id)
);
