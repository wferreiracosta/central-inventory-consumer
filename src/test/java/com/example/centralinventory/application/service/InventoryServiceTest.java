package com.example.centralinventory.application.service;

import com.example.centralinventory.application.dto.EventDTO;
import com.example.centralinventory.domain.model.enums.OperationEnum;
import com.example.centralinventory.infrastructure.adapter.out.persistence.ProductRepository;
import com.example.centralinventory.infrastructure.adapter.out.persistence.entity.ProductEntity;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;
import static org.mockito.MockitoAnnotations.openMocks;

public class InventoryServiceTest {

    @Mock
    private ProductRepository respository;

    private InventoryService service;

    @BeforeEach
    void setUp() {
        openMocks(this);
        service = new InventoryService(respository);
    }

    @ParameterizedTest
    @CsvSource(value = {
            "1,1,INCREMENT",
            "1,1,DECREMENT"
    }, nullValues = "null")
    @DisplayName("Testing product not found")
    void testingNotFoundProduct(Long sku, Long quantity, OperationEnum operationEnum) {
        final var event = new EventDTO(sku, quantity, operationEnum);
        when(respository.findBySku(event.sku())).thenReturn(Optional.empty());
        service.applyEvent(event);
        verify(respository, times(0)).save(any(ProductEntity.class));
    }

    @ParameterizedTest
    @CsvSource(value = {
            "1,1,INCREMENT",
            "1,1,DECREMENT",
            "1,2,DECREMENT"
    }, nullValues = "null")
    @DisplayName("Should correctly adjust quantity for increment and decrement operations")
    void shouldAdjustQuantityAccordingToOperation(Long sku, Long quantity, OperationEnum operationEnum) {
        final var event = new EventDTO(sku, quantity, operationEnum);

        final var entity = new ProductEntity();
        entity.setId(1L);
        entity.setQuantity(2);
        entity.setSku(sku);

        when(respository.findBySku(event.sku())).thenReturn(Optional.of(entity));

        final var expectedEntity = new ProductEntity();
        expectedEntity.setSku(sku);
        expectedEntity.setQuantity(entity.getQuantity());

        if (operationEnum == OperationEnum.INCREMENT) {
            expectedEntity.increment(quantity);
        } else {
            expectedEntity.decrement(quantity);
        }

        service.applyEvent(event);

        final var captor = ArgumentCaptor.forClass(ProductEntity.class);
        verify(respository, times(1)).save(captor.capture());
        verify(respository, times(1)).findBySku(event.sku());

        ProductEntity saved = captor.getValue();
        assertEquals(expectedEntity.getQuantity(), saved.getQuantity());
        assertEquals(expectedEntity.getSku(), saved.getSku());
    }

    @Test
    @DisplayName("should create a new product")
    void shouldCreateANewProduct(){
        final var event = new EventDTO(1L, 10L, OperationEnum.CREATE);

        final var entity = new ProductEntity();
        entity.setQuantity(event.quantity());
        entity.setSku(event.sku());


        final var expectedEntity = new ProductEntity();
        entity.setId(1L);
        expectedEntity.setSku(event.sku());
        expectedEntity.setQuantity(entity.getQuantity());

        when(respository.save(entity)).thenReturn(expectedEntity);

        service.applyEvent(event);

        final var captor = ArgumentCaptor.forClass(ProductEntity.class);
        verify(respository, times(1)).save(captor.capture());

        ProductEntity saved = captor.getValue();
        assertEquals(expectedEntity.getQuantity(), saved.getQuantity());
        assertEquals(expectedEntity.getSku(), saved.getSku());
    }

}
