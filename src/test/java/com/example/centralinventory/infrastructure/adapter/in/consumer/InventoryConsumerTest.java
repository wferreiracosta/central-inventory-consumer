package com.example.centralinventory.infrastructure.adapter.in.consumer;

import com.example.centralinventory.application.dto.EventDTO;
import com.example.centralinventory.application.port.in.InventoryUseCase;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.errors.SerializationException;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.kafka.support.serializer.JsonDeserializer;

import static com.example.centralinventory.application.port.in.AdjustmentResult.APPLIED;
import static com.example.centralinventory.domain.model.enums.OperationEnum.CREATE;
import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class InventoryConsumerTest {

    private static final ValidatorFactory FACTORY = Validation.buildDefaultValidatorFactory();

    private final InventoryUseCase useCase = mock(InventoryUseCase.class);
    private final InventoryConsumer listener = new InventoryConsumer(useCase, FACTORY.getValidator());

    @AfterAll
    static void closeValidatorFactory() {
        FACTORY.close();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"quantity\":1,\"operation\":\"create\"}",
            "{\"sku\":1,\"operation\":\"create\"}",
            "{\"sku\":1,\"quantity\":1}",
            "{\"sku\":\"\",\"quantity\":1,\"operation\":\"create\"}",
            "{\"sku\":\"   \",\"quantity\":1,\"operation\":\"create\"}",
            "{\"sku\":null,\"quantity\":1,\"operation\":\"create\"}",
            "{\"sku\":1,\"quantity\":null,\"operation\":\"create\"}",
            "{\"sku\":1,\"quantity\":1,\"operation\":null}",
            "{\"sku\":1,\"quantity\":-1,\"operation\":\"create\"}"
    })
    void rejectsInvalidEventsBeforeCallingUseCase(String json) {
        var event = deserialize(json);
        assertThrows(ConstraintViolationException.class, () -> listener.consume(event));
        verifyNoInteractions(useCase);
    }

    @Test
    void acceptsZeroQuantityWithoutRestrictingSkuSign() {
        when(useCase.applyEvent(new EventDTO("-1", 0L, CREATE))).thenReturn(APPLIED);
        listener.consume(deserialize("{\"sku\":-1,\"quantity\":0,\"operation\":\"create\"}"));
        verify(useCase).applyEvent(new EventDTO("-1", 0L, CREATE));
    }

    @ParameterizedTest
    @ValueSource(strings = {"true", "false", "1.0", "1e2", "[]", "{}"})
    void rejectsNonTextAndNonIntegerSku(String token) {
        String json = "{\"sku\":%s,\"quantity\":1,\"operation\":\"create\"}".formatted(token);
        assertThrows(SerializationException.class, () -> listener.consume(deserialize(json)));
        verifyNoInteractions(useCase);
    }

    @Test
    void unknownOperationFailsDuringConversionBeforeValidation() {
        var json = "{\"sku\":1,\"quantity\":1,\"operation\":\"unknown\"}";
        assertThrows(SerializationException.class, () -> listener.consume(deserialize(json)));
        verifyNoInteractions(useCase);
    }

    private ConsumerRecord<String, EventDTO> deserialize(String json) {
        try (var reader = new JsonDeserializer<>(EventDTO.class)) {
            return new ConsumerRecord<>("central-inventory-adjust", 0, 0L, null,
                    reader.deserialize("central-inventory-adjust", json.getBytes(UTF_8)));
        }
    }
}
