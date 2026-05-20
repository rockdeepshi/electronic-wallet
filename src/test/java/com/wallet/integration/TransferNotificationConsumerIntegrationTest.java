package com.wallet.integration;

import io.qameta.allure.Epic;
import io.qameta.allure.Feature;
import io.qameta.allure.Story;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.test.context.EmbeddedKafka;
import org.springframework.test.context.TestPropertySource;

import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

/**
 * Kafka integration tests for transfer notification consumer behavior.
 */
@Epic("Electronic Wallet")
@Feature("Kafka Notification Consumer")
@Tag("integration")
@Tag("kafka")
@DisplayName("Kafka 转账通知消费者集成测试")
@SpringBootTest
@EmbeddedKafka(
        partitions = 1,
        topics = TransferNotificationConsumerIntegrationTest.TOPIC,
        bootstrapServersProperty = "spring.kafka.bootstrap-servers")
@TestPropertySource(properties = {
        "wallet.kafka.topic=" + TransferNotificationConsumerIntegrationTest.TOPIC,
        "spring.kafka.consumer.group-id=wallet-notification-test-group",
        "spring.kafka.consumer.auto-offset-reset=earliest",
        "spring.kafka.listener.ack-mode=manual"
})
class TransferNotificationConsumerIntegrationTest extends AbstractWalletIntegrationTest {

    static final String TOPIC = "wallet.outbox.transfer.test";

    @Autowired
    private KafkaTemplate<String, String> kafkaTemplate;

    @Test
    @Story("Idempotent message consumption")
    @DisplayName("消费者应处理转账事件并幂等记录 processed_event")
    @SuppressWarnings("null")
    void consumesTransferEventAndRecordsProcessedEventIdempotently() throws Exception {
        String eventId = UUID.randomUUID().toString();
        String payload = "{\"eventId\":\"" + eventId + "\",\"eventType\":\"TRANSFER_COMPLETED\"}";

        kafkaTemplate.send(TOPIC, eventId, payload).get(10, TimeUnit.SECONDS);

        await().atMost(Duration.ofSeconds(10)).untilAsserted(() ->
                assertThat(processedEventCount(eventId)).isEqualTo(1L));

        kafkaTemplate.send(TOPIC, eventId, payload).get(10, TimeUnit.SECONDS);

        await().during(Duration.ofSeconds(1)).atMost(Duration.ofSeconds(3)).untilAsserted(() ->
                assertThat(processedEventCount(eventId)).isEqualTo(1L));
    }

    private Long processedEventCount(String eventId) {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM processed_event WHERE event_id = ?",
                Long.class,
                eventId);
    }
}
