package com.example.centralinventory.infrastructure.adapter.in.consumer;

import com.example.centralinventory.application.dto.EventDTO;
import com.example.centralinventory.application.port.in.InventoryUseCase;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class InventoryConsumer {

    private final InventoryUseCase useCase;
    private final Validator validator;

    @KafkaListener(topics = "${app.kafka.topic.adjust}")
    public void consume(EventDTO event) {
        var violations = validator.validate(event);
        if (!violations.isEmpty()) {
            throw new ConstraintViolationException(violations);
        }
        log.info("Payload recebido do Kafka: {}", event);
        this.useCase.applyEvent(event);
        log.info("Finalizado processamento da mensagem: {}", event);
    }

}
