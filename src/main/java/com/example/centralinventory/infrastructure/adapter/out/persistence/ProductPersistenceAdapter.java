package com.example.centralinventory.infrastructure.adapter.out.persistence;

import com.example.centralinventory.application.port.out.ProductPort;
import com.example.centralinventory.domain.model.Product;
import com.example.centralinventory.infrastructure.adapter.out.persistence.entity.ProductEntity;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Optional;

@Component
@RequiredArgsConstructor
public class ProductPersistenceAdapter implements ProductPort {

    private final ProductRepository repository;

    @Override
    public Optional<Product> findBySku(long sku) {
        return repository.findBySku(sku).map(this::toDomain);
    }

    @Override
    public Product save(Product product) {
        ProductEntity entity = toEntity(product);
        ProductEntity savedEntity = repository.save(entity);
        return toDomain(savedEntity);
    }

    private Product toDomain(ProductEntity entity) {
        return new Product(entity.getId(), entity.getSku(), entity.getQuantity());
    }

    private ProductEntity toEntity(Product product) {
        ProductEntity entity = new ProductEntity();
        entity.setId(product.getId());
        entity.setSku(product.getSku());
        entity.setQuantity(product.getQuantity());
        return entity;
    }
}
