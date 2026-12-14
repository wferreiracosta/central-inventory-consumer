package com.example.centralinventory.integration;

import com.example.centralinventory.application.dto.EventDTO;
import com.example.centralinventory.application.service.InventoryService;
import com.example.centralinventory.domain.model.Product;
import com.example.centralinventory.infrastructure.adapter.in.consumer.InventoryConsumer;
import com.example.centralinventory.infrastructure.adapter.out.persistence.ProductPersistenceAdapter;
import com.example.centralinventory.infrastructure.adapter.out.persistence.ProductRepository;
import jakarta.validation.Validation;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.mock.mockito.SpyBean;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;

import static com.example.centralinventory.domain.model.enums.OperationEnum.CREATE;
import static com.example.centralinventory.domain.model.enums.OperationEnum.INCREMENT;
import static java.util.concurrent.TimeUnit.SECONDS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

@DataJpaTest
@Import({InventoryService.class, ProductPersistenceAdapter.class})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@Timeout(20)
class InventoryConcurrencyTest {

    @Autowired
    private InventoryService service;

    @Autowired
    private ProductRepository repository;

    @SpyBean
    private ProductPersistenceAdapter adapter;

    @AfterEach
    void clearProducts() {
        repository.deleteAll();
    }

    @Test
    void competingCreationsRecheckAfterRollback() throws Exception {
        var writes = new CyclicBarrier(2);
        doAnswer(call -> {
            writes.await(5, SECONDS);
            return call.callRealMethod();
        }).when(adapter).save(any(Product.class));

        var create = new EventDTO("1", 10L, CREATE);
        concurrently(create, create);

        verify(adapter, times(3)).findBySku("1");
        assertThat(repository.count()).isOne();
        assertThat(repository.findBySku("1").orElseThrow().getQuantity()).isEqualTo(10);
    }

    @Test
    void concurrentIncrementsKeepBothChanges() throws Exception {
        service.applyEvent(new EventDTO("1", 10L, CREATE));
        var reads = new CyclicBarrier(2);
        doAnswer(call -> {
            reads.await(5, SECONDS);
            return call.callRealMethod();
        }).when(adapter).findBySku("1");

        concurrently(new EventDTO("1", 2L, INCREMENT), new EventDTO("1", 3L, INCREMENT));

        assertThat(repository.findBySku("1").orElseThrow().getQuantity()).isEqualTo(15);
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void logsCommittedAndIgnoredEvents(CapturedOutput output) {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var listener = new InventoryConsumer(service, factory.getValidator());
            var create = new EventDTO("1", 10L, CREATE);
            listener.consume(new ConsumerRecord<>("adjust", 2, 10L, null, create));
            listener.consume(new ConsumerRecord<>("adjust", 2, 11L, null, create));
            listener.consume(new ConsumerRecord<>("adjust", 2, 12L, null, new EventDTO("2", 1L, INCREMENT)));
        }
        assertThat(output.getOut())
                .containsPattern("topic=adjust partition=2 offset=10 operation=CREATE durationNs=[0-9]+ result=APPLIED")
                .containsPattern("topic=adjust partition=2 offset=11 operation=CREATE durationNs=[0-9]+ result=DUPLICATE_CREATE")
                .containsPattern("topic=adjust partition=2 offset=12 operation=INCREMENT durationNs=[0-9]+ result=SKU_NOT_FOUND")
                .doesNotContain("EventDTO[");
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void failureAfterFlushRollsBackChanges(CapturedOutput output) {
        service.applyEvent(new EventDTO("1", 10L, CREATE));
        doAnswer(call -> {
            call.callRealMethod();
            throw new IllegalStateException("After flush");
        }).when(adapter).save(any(Product.class));

        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var listener = new InventoryConsumer(service, factory.getValidator());
            var increment = new EventDTO("1", 2L, INCREMENT);
            assertThatThrownBy(() -> listener.consume(new ConsumerRecord<>("adjust", 2, 13L, null, increment)))
                    .isInstanceOf(IllegalStateException.class).hasMessage("After flush");
        }
        assertThat(output.getOut())
                .containsPattern("topic=adjust partition=2 offset=13 operation=INCREMENT durationNs=[0-9]+ attempt=FAILED")
                .doesNotContain("result=APPLIED", "EventDTO[");
        assertThat(repository.findBySku("1").orElseThrow().getQuantity()).isEqualTo(10);
    }

    @Test
    void unrelatedIntegrityFailuresAreNotRetried() {
        var failure = new DataIntegrityViolationException("Other constraint");
        doThrow(failure).when(adapter).save(any(Product.class));

        assertThatThrownBy(() -> service.applyEvent(new EventDTO("1", 10L, CREATE))).isSameAs(failure);
        verify(adapter).findBySku("1");
    }

    private void concurrently(EventDTO first, EventDTO second) throws Exception {
        var pool = Executors.newFixedThreadPool(2);
        try {
            var left = pool.submit(() -> service.applyEvent(first));
            var right = pool.submit(() -> service.applyEvent(second));
            left.get(8, SECONDS);
            right.get(8, SECONDS);
        } finally {
            pool.shutdownNow();
        }
    }
}
