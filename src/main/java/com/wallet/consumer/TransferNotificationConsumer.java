package com.wallet.consumer;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.wallet.outbox.ProcessedEvent;
import com.wallet.outbox.ProcessedEventMapper;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

/**
 * Kafka consumer for transfer notification events.
 *
 * <p>Consumes from the {@code wallet.outbox.transfer} topic that Debezium
 * populates from the outbox_event table binlog. Implements idempotent processing
 * by checking the {@code processed_event} table before handling each event.
 *
 * <p>Manual ack: only commits the offset after successful processing.
 */
@Component
public class TransferNotificationConsumer {

    private static final Logger log = LoggerFactory.getLogger(TransferNotificationConsumer.class);

    private final ProcessedEventMapper processedEventMapper;

    public TransferNotificationConsumer(ProcessedEventMapper processedEventMapper) {
        this.processedEventMapper = processedEventMapper;
    }

    @KafkaListener(topics = "${wallet.kafka.topic:wallet.outbox.transfer}")
    public void onTransferEvent(ConsumerRecord<String, String> record, Acknowledgment ack) {
        String eventId = record.key();
        String payload = record.value();
        log.info("Received transfer event: eventId={}, topic={}, partition={}, offset={}",
                eventId, record.topic(), record.partition(), record.offset());

        try {
            // Idempotency check: skip if already processed
            if (isAlreadyProcessed(eventId)) {
                log.info("Event eventId={} already processed, skipping", eventId);
                ack.acknowledge();
                return;
            }

            // TODO: Integrate with real notification system (email, push, SMS, etc.)
            // For now, just log the event as a notification placeholder
            log.info("Processing transfer notification: {}", payload);

            // Record the event as processed
            ProcessedEvent processed = new ProcessedEvent();
            processed.setEventId(eventId);
            processed.setTopic(record.topic());
            processed.setPartitionOffset(record.offset());
            processed.setProcessedAt(LocalDateTime.now());
            processedEventMapper.insert(processed);

            ack.acknowledge();
            log.info("Successfully processed event eventId={}", eventId);
        } catch (Exception e) {
            log.error("Failed to process transfer event eventId={}", eventId, e);
            // Do NOT ack — the message will be re-delivered
        }
    }

    private boolean isAlreadyProcessed(String eventId) {
        return processedEventMapper.selectCount(
                new LambdaQueryWrapper<ProcessedEvent>()
                        .eq(ProcessedEvent::getEventId, eventId)
        ) > 0;
    }
}
