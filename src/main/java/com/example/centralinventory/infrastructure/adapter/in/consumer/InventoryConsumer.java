package com.example.centralinventory.infrastructure.adapter.in.consumer;

import com.example.centralinventory.application.dto.EventDTO;
import com.example.centralinventory.application.port.in.InventoryUseCase;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class InventoryConsumer {

    private final InventoryUseCase useCase;
    private final Validator validator;

    @KafkaListener(topics = "${app.kafka.topic.adjust}")
    public void consume(ConsumerRecord<String, EventDTO> record) {
        long start = System.nanoTime();
        var event = record.value();
        try {
            var violations = validator.validate(event);
            if (!violations.isEmpty()) {
                throw new ConstraintViolationException(violations);
            }
            var result = useCase.applyEvent(event);
            log.info("topic={} partition={} offset={} operation={} durationNs={} result={}",
                    record.topic(), record.partition(), record.offset(), event.operation(),
                    System.nanoTime() - start, result);
        } catch (RuntimeException failure) {
            log.warn("topic={} partition={} offset={} operation={} durationNs={} attempt=FAILED error={}",
                    record.topic(), record.partition(), record.offset(), event == null ? null : event.operation(),
                    System.nanoTime() - start, failure.getClass().getSimpleName());
            throw failure;
        }
    }
}
