package com.example.centralinventory.integration;

import com.example.centralinventory.domain.model.enums.OperationEnum;
import com.example.centralinventory.infrastructure.adapter.out.persistence.ProductRepository;
import com.example.centralinventory.infrastructure.adapter.out.persistence.entity.ProductEntity;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.test.EmbeddedKafkaBroker;
import org.springframework.kafka.test.context.EmbeddedKafka;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;

import java.time.Duration;

import static java.lang.String.format;
import static org.assertj.core.api.AssertionsForClassTypes.assertThat;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@TestPropertySource(locations = {"classpath:application-test.properties"})
@EmbeddedKafka(partitions = 1, topics = {"central-inventory-adjust"})
class InventoryConsumerIntegrationTest {

    @Autowired
    private EmbeddedKafkaBroker embeddedKafkaBroker;

    @Autowired
    private ProductRepository repository;

    @Autowired
    private KafkaTemplate<String, String> kafkaTemplate;

    @AfterEach
    void tearDown() {
        repository.deleteAll();
    }

    @ParameterizedTest
    @CsvSource(value = {
            "1,1,INCREMENT,3,2",
            "2,1,DECREMENT,1,2"
    }, nullValues = "null")
    @DisplayName("Should consume message and update database")
    void shouldConsumeMessageAndUpdateDatabase(Long sku, Long quantity, OperationEnum operationEnum, Long result, Long initialQuantity) throws Exception {
        final var entity = new ProductEntity();
        entity.setQuantity(initialQuantity);
        entity.setSku(sku);
        repository.save(entity);

        var message = format("{\"sku\": %s,\"quantity\": %s,\"operation\": \"%s\"}", sku, quantity, operationEnum.toString().toLowerCase());

        kafkaTemplate.send(new ProducerRecord<>("central-inventory-adjust", message));
        kafkaTemplate.flush();

        Awaitility.await().atMost(Duration.ofSeconds(5))
                .pollInterval(Duration.ofMillis(100))
                .untilAsserted(() -> {
                    var product = repository.findBySku(sku);
                    assertThat(product).isPresent();
                    assertThat(product.get().getQuantity()).isEqualTo(result);
                });
    }

    @ParameterizedTest
    @CsvSource(value = {
            "3,1,CREATE"
    }, nullValues = "null")
    @DisplayName("Should consume message and create a new product")
    void shouldConsumeMessageAndCreateANewProduct(Long sku, Long quantity, OperationEnum operationEnum) throws InterruptedException {
        final var entity = new ProductEntity();
        entity.setQuantity(quantity);
        entity.setSku(sku);

        var message = format("{\"sku\": %s,\"quantity\": %s,\"operation\": \"%s\"}", sku, quantity, operationEnum.toString().toLowerCase());

        kafkaTemplate.send(new ProducerRecord<>("central-inventory-adjust", message));
        kafkaTemplate.flush();

        Thread.sleep(2000);


        Awaitility.await().atMost(Duration.ofSeconds(5))
                .pollInterval(Duration.ofMillis(100))
                .untilAsserted(() -> {
                    var product = repository.findBySku(entity.getSku());
                    assertThat(product).isPresent();
                    assertThat(product.get().getQuantity()).isEqualTo(entity.getQuantity());
                    assertThat(product.get().getSku()).isEqualTo(entity.getSku());
                });
    }

}
