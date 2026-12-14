package com.example.centralinventory.infrastructure.adapter.in.consumer;

import com.example.centralinventory.application.dto.EventDTO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.kafka.listener.CommonErrorHandler;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.kafka.listener.RetryListener;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class InventoryRecoveryLogger implements RetryListener, SmartInitializingSingleton {

    private final CommonErrorHandler errorHandler;

    @Override
    public void afterSingletonsInstantiated() {
        if (errorHandler instanceof DefaultErrorHandler handler) {
            handler.setRetryListeners(this);
        }
    }

    @Override
    public void failedDelivery(ConsumerRecord<?, ?> record, Exception failure, int attempt) {
        // Only confirmed recovery is a final outcome. Delivery attempts are logged by the listener.
    }

    @Override
    public void recovered(ConsumerRecord<?, ?> record, Exception failure) {
        var operation = record.value() instanceof EventDTO event ? event.operation() : null;
        log.error("topic={} partition={} offset={} operation={} recordAgeMs={} result=ISOLATED",
                record.topic(), record.partition(), record.offset(), operation == null ? "UNKNOWN" : operation,
                record.timestamp() < 0 ? "UNKNOWN" : System.currentTimeMillis() - record.timestamp());
    }
}
