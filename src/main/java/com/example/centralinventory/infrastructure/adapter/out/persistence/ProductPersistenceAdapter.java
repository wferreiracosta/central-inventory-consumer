package com.example.centralinventory.infrastructure.adapter.out.persistence;

import com.example.centralinventory.application.port.out.DuplicateSkuException;
import com.example.centralinventory.application.port.out.ProductPort;
import com.example.centralinventory.domain.model.Product;
import com.example.centralinventory.infrastructure.adapter.out.persistence.entity.ProductEntity;
import lombok.RequiredArgsConstructor;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.regex.Pattern;

@Component
@RequiredArgsConstructor
public class ProductPersistenceAdapter implements ProductPort {

    // H2 reports the backing index name in place of the constraint.
    private static final Pattern SKU_CONSTRAINT = Pattern.compile(
            "(?i)(?:^|\\.)uk_products_sku(?:_index_[0-9a-f]+)?(?: |$)");

    private final ProductRepository repository;

    @Override
    public Optional<Product> findBySku(String sku) {
        return repository.findForUpdateBySku(sku).map(this::toDomain);
    }

    @Override
    public Product save(Product product) {
        ProductEntity entity = toEntity(product);
        try {
            return toDomain(repository.saveAndFlush(entity));
        } catch (DataIntegrityViolationException failure) {
            if (product.getId() == null && failure.getCause() instanceof ConstraintViolationException violation
                    && "23505".equals(violation.getSQLState()) && violation.getConstraintName() != null
                    && SKU_CONSTRAINT.matcher(violation.getConstraintName()).find()) {
                throw new DuplicateSkuException(failure);
            }
            throw failure;
        }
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
