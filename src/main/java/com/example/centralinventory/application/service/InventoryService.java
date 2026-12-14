package com.example.centralinventory.application.service;

import com.example.centralinventory.application.dto.EventDTO;
import com.example.centralinventory.application.port.in.InventoryUseCase;
import com.example.centralinventory.application.port.out.DuplicateSkuException;
import com.example.centralinventory.application.port.out.ProductPort;
import com.example.centralinventory.domain.model.Product;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import static com.example.centralinventory.domain.model.enums.OperationEnum.CREATE;
import static org.springframework.transaction.TransactionDefinition.PROPAGATION_REQUIRES_NEW;

@Slf4j
@Service
public class InventoryService implements InventoryUseCase {

    private final ProductPort productPort;
    private final TransactionTemplate transaction;

    public InventoryService(ProductPort productPort, PlatformTransactionManager manager) {
        this.productPort = productPort;
        this.transaction = new TransactionTemplate(manager);
        transaction.setPropagationBehavior(PROPAGATION_REQUIRES_NEW);
    }

    @Override
    public void applyEvent(EventDTO event) {
        try {
            transaction.executeWithoutResult(status -> adjust(event));
        } catch (DuplicateSkuException conflict) {
            if (event.operation() != CREATE) {
                throw conflict;
            }
            // The failed insert has rolled back. Recheck the winning creation once.
            transaction.executeWithoutResult(status -> createNewProduct(event));
        }
    }

    private void adjust(EventDTO event) {
        switch (event.operation()) {
            case CREATE -> createNewProduct(event);
            case INCREMENT -> incrementProduct(event);
            case DECREMENT -> decrementProduct(event);
            default -> log.warn("Operação desconhecida: {}", event.operation());
        }
    }

    private void createNewProduct(EventDTO event) {
        productPort.findBySku(event.sku()).ifPresentOrElse(
                product -> log.warn("Produto com SKU {} já existe. Ignorando evento de criação.", event.sku()),
                () -> {
                    Product newProduct = Product.create(event.sku(), event.quantity());
                    productPort.save(newProduct);
                }
        );
    }

    private void incrementProduct(EventDTO event) {
        productPort.findBySku(event.sku()).ifPresentOrElse(
                product -> {
                    product.increment(event.quantity());
                    productPort.save(product);
                },
                () -> log.warn("Produto com SKU {} não encontrado para incrementar.", event.sku())
        );
    }

    private void decrementProduct(EventDTO event) {
        productPort.findBySku(event.sku()).ifPresentOrElse(
                product -> {
                    product.decrement(event.quantity());
                    productPort.save(product);
                },
                () -> log.warn("Produto com SKU {} não encontrado para decrementar.", event.sku())
        );
    }
}
