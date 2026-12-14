package com.example.centralinventory.integration;

import com.example.centralinventory.application.dto.EventDTO;
import com.example.centralinventory.infrastructure.adapter.out.persistence.ProductRepository;
import com.example.centralinventory.infrastructure.adapter.out.persistence.entity.ProductEntity;
import com.fasterxml.jackson.databind.exc.InvalidFormatException;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.errors.SerializationException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.kafka.config.KafkaListenerEndpointRegistry;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.serializer.JsonDeserializer;
import org.springframework.kafka.test.context.EmbeddedKafka;
import org.springframework.kafka.test.utils.ContainerTestUtils;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;

import java.time.Duration;

import static java.nio.charset.StandardCharsets.UTF_8;
import static java.util.concurrent.TimeUnit.SECONDS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;

@SpringBootTest
@ActiveProfiles("test")
@DirtiesContext
@EmbeddedKafka(partitions = 1, topics = InventoryConsumerIntegrationTest.TOPIC)
class InventoryConsumerIntegrationTest {

    static final String TOPIC = "central-inventory-adjust";

    @Autowired
    private KafkaListenerEndpointRegistry registry;

    @Autowired
    private ProductRepository repository;

    @Autowired
    private KafkaTemplate<String, String> kafkaTemplate;

    @BeforeEach
    void awaitAssignment() {
        var containers = registry.getListenerContainers();
        assertThat(containers).isNotEmpty();
        containers.forEach(container -> ContainerTestUtils.waitForAssignment(container, 1));
    }

    @AfterEach
    void tearDown() {
        repository.deleteAll();
    }

    @Test
    void appliesProducerEventsInOrderOnTheSamePartition() throws Exception {
        int partition = send(producerRecord("123", 5, "create"));
        awaitQuantity(123, 5);
        assertThat(send(producerRecord("123", 2, "increment"))).isEqualTo(partition);
        awaitQuantity(123, 7);
        assertThat(send(producerRecord("123", 3, "decrement"))).isEqualTo(partition);
        awaitQuantity(123, 4);
    }

    @ParameterizedTest
    @CsvSource({"1,increment,3", "2,decrement,1", "3,create,1"})
    void acceptsLegacyNumericSkuWithoutKeyOrHeader(long sku, String operation, long expected) throws Exception {
        if (!operation.equals("create")) {
            var entity = new ProductEntity();
            entity.setQuantity(2);
            entity.setSku(sku);
            repository.save(entity);
        }

        var json = "{\"sku\":%d,\"quantity\":1,\"operation\":\"%s\"}".formatted(sku, operation);
        send(new ProducerRecord<>(TOPIC, json));
        awaitQuantity(sku, expected);
    }

    // Temporary characterization of Long conversion pending a catalog decision on SKU identity.
    @ParameterizedTest
    @ValueSource(strings = {"create", "increment", "decrement"})
    void characterizesCurrentSkuConversionOutsideTheBroker(String operation) {
        try (var reader = new JsonDeserializer<>(EventDTO.class)) {
            var letters = producerRecord("A12", 2, operation);
            assertThatThrownBy(() -> reader.deserialize(TOPIC, letters.headers(), letters.value().getBytes(UTF_8)))
                    .isInstanceOf(SerializationException.class)
                    .hasRootCauseInstanceOf(InvalidFormatException.class);

            var padded = producerRecord("00123", 2, operation);
            var event = reader.deserialize(TOPIC, padded.headers(), padded.value().getBytes(UTF_8));
            assertThat(event.sku()).isEqualTo(123L);
        }
    }

    private ProducerRecord<String, String> producerRecord(String sku, long quantity, String operation) {
        var json = "{\"sku\":\"%s\",\"quantity\":%d,\"operation\":\"%s\"}".formatted(sku, quantity, operation);
        var record = new ProducerRecord<>(TOPIC, sku, json);
        record.headers().add("__TypeId__", EventDTO.class.getName().getBytes(UTF_8));
        return record;
    }

    private int send(ProducerRecord<String, String> record) throws Exception {
        return kafkaTemplate.send(record).get(10, SECONDS).getRecordMetadata().partition();
    }

    private void awaitQuantity(long sku, long expected) {
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() ->
                assertThat(repository.findBySku(sku)).hasValueSatisfying(product -> {
                    assertThat(product.getSku()).isEqualTo(sku);
                    assertThat(product.getQuantity()).isEqualTo(expected);
                }));
    }
}
