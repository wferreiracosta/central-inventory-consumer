package com.example.centralinventory.infrastructure.adapter.out.persistence;

import com.example.centralinventory.infrastructure.adapter.out.persistence.entity.ProductEntity;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

import java.util.Optional;

public interface ProductRepository extends JpaRepository<ProductEntity, Long> {

    Optional<ProductEntity> findBySku(String sku);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<ProductEntity> findForUpdateBySku(String sku);

}
