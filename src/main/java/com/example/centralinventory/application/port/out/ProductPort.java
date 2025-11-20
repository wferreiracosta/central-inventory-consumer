package com.example.centralinventory.application.port.out;

import com.example.centralinventory.domain.model.Product;

import java.util.Optional;

public interface ProductPort {

    Optional<Product> findBySku(long sku);

    Product save(Product product);

}
