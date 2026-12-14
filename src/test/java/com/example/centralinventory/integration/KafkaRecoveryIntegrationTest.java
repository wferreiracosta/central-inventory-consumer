package com.example.centralinventory.integration;

import com.example.centralinventory.infrastructure.adapter.out.persistence.ProductPersistenceAdapter;
import com.example.centralinventory.infrastructure.adapter.out.persistence.ProductRepository;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.serialization.ByteArrayDeserializer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.kafka.core.ProducerFactory;
import org.springframework.boot.test.mock.mockito.SpyBean;
import org.springframework.kafka.config.KafkaListenerEndpointRegistry;
import org.springframework.kafka.core.DefaultKafkaConsumerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.kafka.test.EmbeddedKafkaBroker;
import org.springframework.kafka.test.context.EmbeddedKafka;
import org.springframework.kafka.test.utils.ContainerTestUtils;
import org.springframework.kafka.test.utils.KafkaTestUtils;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;

import java.nio.ByteBuffer;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;

import static java.nio.charset.StandardCharsets.UTF_8;
import static java.util.concurrent.TimeUnit.SECONDS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;


@SpringBootTest
@ActiveProfiles("test")
@DirtiesContext
@EmbeddedKafka(partitions = 1, topics = {KafkaRecoveryIntegrationTest.SOURCE, KafkaRecoveryIntegrationTest.ERROR})
class KafkaRecoveryIntegrationTest {

    static final String SOURCE = "central-inventory-adjust";
    static final String ERROR = "central-inventory-adjust-error";

    @Autowired
    private EmbeddedKafkaBroker broker;
    @Autowired
    private KafkaListenerEndpointRegistry registry;
    @Autowired
    private ProductRepository repository;
    @SpyBean
    private ProductPersistenceAdapter adapter;
    @Autowired
    private KafkaTemplate<Object, Object> template;

    @TestConfiguration
    static class BrokerFailureConfig {
        @Bean
        KafkaTemplate<Object, Object> kafkaTemplate(ProducerFactory<Object, Object> factory) {
            return spy(new KafkaTemplate<>(factory));
        }
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void preservesFailedRecordsAndContinuesInOrderAfterConfirmedRecovery(CapturedOutput output) throws Exception {
        registry.getListenerContainers().forEach(container -> ContainerTestUtils.waitForAssignment(container, 1));
        var properties = KafkaTestUtils.consumerProps("audit", "false", broker);
        var factory = new DefaultKafkaConsumerFactory<>(properties, new StringDeserializer(), new ByteArrayDeserializer());
        try (var consumer = factory.createConsumer()) {
            broker.consumeFromAnEmbeddedTopic(consumer, ERROR);

            var attempts = new AtomicInteger();
            doAnswer(call -> {
                if (attempts.incrementAndGet() == 1) {
                    return CompletableFuture.failedFuture(new IllegalStateException("Missing broker acknowledgment"));
                }
                return call.callRealMethod();
            }).when(template).send(argThat((ProducerRecord<Object, Object> record) -> ERROR.equals(record.topic())));
            doThrow(new IllegalStateException("Temporary outage")).doCallRealMethod().when(adapter).findBySku("3");
            doThrow(new IllegalStateException("Unavailable")).when(adapter).findBySku("4");

            String truncated = "{\"sku\":";
            String invalid = json(2, "unknown");
            long first = send("1", truncated);
            long second = send("2", invalid);
            send("3", json(3, "create"));
            long exhausted = send("4", json(4, "create"));
            send("5", json(5, "create"));

            await().atMost(Duration.ofSeconds(30)).untilAsserted(() -> {
                assertThat(repository.findBySku("3")).isPresent();
                assertThat(repository.findBySku("5")).isPresent();
            });
            assertThat(repository.count()).isEqualTo(2);
            verify(adapter, times(2)).findBySku("3");
            verify(adapter, times(4)).findBySku("4");
            assertThat(attempts.get()).isEqualTo(4);

            var errors = KafkaTestUtils.getRecords(consumer, Duration.ofSeconds(10), 3).iterator();
            assertError(errors.next(), "1", first, truncated);
            assertError(errors.next(), "2", second, invalid);
            assertError(errors.next(), "4", exhausted, "{\"sku\":\"4\",\"quantity\":5,\"operation\":\"create\"}");
            assertThat(errors.hasNext()).isFalse();
            var isolated = output.getOut().lines().filter(line -> line.contains("result=ISOLATED")).toList();
            assertThat(isolated).hasSize(3);
            assertThat(isolated.get(0)).contains("topic=" + SOURCE + " partition=0 offset=" + first + " operation=UNKNOWN");
            assertThat(isolated.get(1)).contains("topic=" + SOURCE + " partition=0 offset=" + second + " operation=UNKNOWN");
            assertThat(isolated.get(2)).contains("topic=" + SOURCE + " partition=0 offset=" + exhausted + " operation=CREATE");
        }
    }

    private String json(long sku, String operation) {
        return "{\"sku\":%d,\"quantity\":5,\"operation\":\"%s\"}".formatted(sku, operation);
    }

    private long send(String key, String value) throws Exception {
        return template.send(SOURCE, 0, key, value).get(10, SECONDS).getRecordMetadata().offset();
    }

    private void assertError(ConsumerRecord<String, byte[]> error, String key, long offset, String value) {
        assertThat(error.key()).isEqualTo(key);
        assertThat(error.value()).isEqualTo(value.getBytes(UTF_8));
        var headers = error.headers();
        assertThat(headers.lastHeader(KafkaHeaders.DLT_ORIGINAL_TOPIC).value()).isEqualTo(SOURCE.getBytes(UTF_8));
        assertThat(ByteBuffer.wrap(headers.lastHeader(KafkaHeaders.DLT_ORIGINAL_PARTITION).value()).getInt()).isZero();
        assertThat(ByteBuffer.wrap(headers.lastHeader(KafkaHeaders.DLT_ORIGINAL_OFFSET).value()).getLong()).isEqualTo(offset);
    }
}
