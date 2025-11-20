package com.example.centralinventory.infrastructure.adapter.out.persistence.entity;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ProductEntityTest {

    @Test
    @DisplayName("Testing product inventory increase")
    void testingIncrement(){
        final var entity = new ProductEntity();
        entity.setQuantity(0);
        entity.increment(1);
        assertEquals(1, entity.getQuantity());
    }

    @Test
    @DisplayName("Testing product inventory decrement")
    void testingDecrement(){
        final var entity = new ProductEntity();
        entity.setQuantity(2);
        entity.decrement(1);
        assertEquals(1, entity.getQuantity());
    }

}
