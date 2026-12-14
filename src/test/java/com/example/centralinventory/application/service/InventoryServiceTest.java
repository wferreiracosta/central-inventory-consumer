package com.example.centralinventory.application.service;

import com.example.centralinventory.application.dto.EventDTO;
import com.example.centralinventory.domain.model.enums.OperationEnum;
import com.example.centralinventory.application.port.out.ProductPort;
import com.example.centralinventory.domain.model.Product;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.springframework.transaction.PlatformTransactionManager;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;
import static org.mockito.MockitoAnnotations.openMocks;

public class InventoryServiceTest {

    @Mock
    private ProductPort productPort;

    private InventoryService service;

    @BeforeEach
    void setUp() {
        openMocks(this);
        service = new InventoryService(productPort, mock(PlatformTransactionManager.class));
    }

    @ParameterizedTest
    @CsvSource(value = {
            "1,1,INCREMENT",
            "1,1,DECREMENT"
    }, nullValues = "null")
    @DisplayName("Testing product not found")
    void testingNotFoundProduct(String sku, Long quantity, OperationEnum operationEnum) {
        final var event = new EventDTO(sku, quantity, operationEnum);
        when(productPort.findBySku(event.sku())).thenReturn(Optional.empty());
        service.applyEvent(event);
        verify(productPort, never()).save(any());
    }

    @ParameterizedTest
    @CsvSource(value = {
            "1,1,INCREMENT,3",
            "1,1,DECREMENT,1",
            "1,2,DECREMENT,0"
    }, nullValues = "null")
    @DisplayName("Should correctly adjust quantity for increment and decrement operations")
    void shouldAdjustQuantityAccordingToOperation(String sku, Long quantity, OperationEnum operationEnum, long expectedQuantity) {
        final var event = new EventDTO(sku, quantity, operationEnum);

        when(productPort.findBySku(sku)).thenReturn(Optional.of(new Product(1L, sku, 2)));

        service.applyEvent(event);

        final var captor = ArgumentCaptor.forClass(Product.class);
        verify(productPort, times(1)).save(captor.capture());
        verify(productPort, times(1)).findBySku(event.sku());

        Product saved = captor.getValue();
        assertEquals(expectedQuantity, saved.getQuantity());
        assertEquals(sku, saved.getSku());
    }

    @Test
    void shouldIgnoreDuplicateCreation() {
        var product = Product.create("1", 5);
        when(productPort.findBySku("1")).thenReturn(Optional.of(product));

        service.applyEvent(new EventDTO("1", 10L, OperationEnum.CREATE));

        assertEquals(5, product.getQuantity());
        verify(productPort, never()).save(any());
    }

    @Test
    void shouldRejectOverflowWithoutSavingOrChangingQuantity() {
        var product = Product.create("1", Long.MAX_VALUE);
        when(productPort.findBySku("1")).thenReturn(Optional.of(product));
        var event = new EventDTO("1", 1L, OperationEnum.INCREMENT);

        assertThrows(ArithmeticException.class, () -> service.applyEvent(event));

        assertEquals(Long.MAX_VALUE, product.getQuantity());
        verify(productPort, never()).save(any());
    }

    @Test
    @DisplayName("should create a new product")
    void shouldCreateANewProduct(){
        final var event = new EventDTO("1", 10L, OperationEnum.CREATE);

        when(productPort.findBySku(event.sku())).thenReturn(Optional.empty());

        service.applyEvent(event);

        final var captor = ArgumentCaptor.forClass(Product.class);
        verify(productPort, times(1)).save(captor.capture());

        Product saved = captor.getValue();
        assertEquals(event.quantity(), saved.getQuantity());
        assertEquals(event.sku(), saved.getSku());
    }

}
