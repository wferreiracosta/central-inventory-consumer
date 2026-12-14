package com.example.centralinventory.application.service;

import com.example.centralinventory.application.dto.EventDTO;
import com.example.centralinventory.application.port.in.AdjustmentResult;
import com.example.centralinventory.application.port.in.InventoryUseCase;
import com.example.centralinventory.application.port.out.DuplicateSkuException;
import com.example.centralinventory.application.port.out.ProductPort;
import com.example.centralinventory.domain.model.Product;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import static com.example.centralinventory.domain.model.enums.OperationEnum.CREATE;
import static org.springframework.transaction.TransactionDefinition.PROPAGATION_REQUIRES_NEW;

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
    public AdjustmentResult applyEvent(EventDTO event) {
        try {
            return transaction.execute(status -> adjust(event));
        } catch (DuplicateSkuException conflict) {
            if (event.operation() != CREATE) {
                throw conflict;
            }
            // The failed insert has rolled back. Recheck the winning creation once.
            return transaction.execute(status -> adjust(event));
        }
    }

    private AdjustmentResult adjust(EventDTO event) {
        var existing = productPort.findBySku(event.sku());
        if (event.operation() == CREATE) {
            if (existing.isPresent()) {
                return AdjustmentResult.DUPLICATE_CREATE;
            }
            productPort.save(Product.create(event.sku(), event.quantity()));
            return AdjustmentResult.APPLIED;
        }
        if (existing.isEmpty()) {
            return AdjustmentResult.SKU_NOT_FOUND;
        }
        var product = existing.get();
        switch (event.operation()) {
            case INCREMENT -> product.increment(event.quantity());
            case DECREMENT -> product.decrement(event.quantity());
            default -> throw new IllegalArgumentException("Unknown inventory operation");
        }
        productPort.save(product);
        return AdjustmentResult.APPLIED;
    }
}
