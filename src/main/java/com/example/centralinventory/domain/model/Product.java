package com.example.centralinventory.domain.model;

import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public class Product {

    private final Long id;
    private final String sku;
    private long quantity;

    public static Product create(String sku, long quantity) {
        if (quantity < 0) {
            throw new IllegalArgumentException("A quantidade inicial não pode ser negativa.");
        }
        return new Product(null, sku, quantity);
    }

    public void increment(long value) {
        if (value < 0) {
            throw new IllegalArgumentException("O valor de incremento não pode ser negativo.");
        }
        this.quantity = Math.addExact(this.quantity, value);
    }

    public void decrement(long value) {
        if (value < 0) {
            throw new IllegalArgumentException("O valor de decremento não pode ser negativo.");
        }
        if (value >= this.quantity) {
            this.quantity = 0;
            return;
        }
        this.quantity -= value;
    }
}
