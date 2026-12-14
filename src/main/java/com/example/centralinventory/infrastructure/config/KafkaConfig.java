package com.example.centralinventory.infrastructure.config;

import com.example.centralinventory.application.dto.EventDTO;
import jakarta.validation.ConstraintViolationException;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.serialization.ByteArraySerializer;
import org.apache.kafka.common.serialization.StringSerializer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.kafka.KafkaProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.core.ProducerFactory;
import org.springframework.kafka.listener.CommonErrorHandler;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.kafka.support.serializer.DelegatingByTypeSerializer;
import org.springframework.kafka.support.serializer.JsonSerializer;
import org.springframework.util.backoff.FixedBackOff;

import java.util.Map;

@Configuration
public class KafkaConfig {

    @Bean
    public ProducerFactory<Object, Object> kafkaProducerFactory(KafkaProperties properties) {
        var factory = new DefaultKafkaProducerFactory<Object, Object>(properties.buildProducerProperties());
        factory.setValueSerializer(new DelegatingByTypeSerializer(Map.of(
                byte[].class, new ByteArraySerializer(),
                EventDTO.class, new JsonSerializer<EventDTO>(),
                String.class, new StringSerializer())));
        return factory;
    }

    @Bean
    public CommonErrorHandler kafkaErrorHandler(KafkaTemplate<Object, Object> template,
            @Value("${app.kafka.topic.adjust}") String source,
            @Value("${app.kafka.topic.error}") String destination) {
        if (destination.isBlank() || destination.equals(source)) {
            throw new IllegalArgumentException("Configure um tópico de erro distinto do tópico de ajustes.");
        }
        var recoverer = new DeadLetterPublishingRecoverer(template,
                (record, failure) -> new TopicPartition(destination, record.partition()));
        recoverer.setFailIfSendResultIsError(true);

        var handler = new DefaultErrorHandler(recoverer, new FixedBackOff(1000L, 3));
        handler.addNotRetryableExceptions(ConstraintViolationException.class, ArithmeticException.class);
        return handler;
    }
}
