package com.example.centralinventory.domain.model;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ProductTest {

    @Test
    @DisplayName("Testing product inventory increase")
    void testingIncrement(){
        final var product = Product.create(1, 0);
        product.increment(1);
        assertEquals(1, product.getQuantity());
    }

    @Test
    @DisplayName("Testing product inventory decrement")
    void testingDecrement(){
        final var product = Product.create(1, 2);
        product.decrement(1);
        assertEquals(1, product.getQuantity());
    }

}
