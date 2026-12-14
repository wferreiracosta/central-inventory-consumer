package com.example.centralinventory.domain.model;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ProductTest {

    @Test
    void shouldIncrementFromZero() {
        var product = Product.create("1", 0);
        assertEquals(0, product.getQuantity());
        product.increment(1);
        assertEquals(1, product.getQuantity());
    }

    @Test
    void shouldAcceptZeroIncrement() {
        var product = Product.create("1", 2);
        product.increment(0);
        assertEquals(2, product.getQuantity());
    }

    @ParameterizedTest
    @CsvSource({"0,2", "1,1", "2,0", "3,0"})
    void shouldDecrementWithoutGoingBelowZero(long amount, long expected) {
        var product = Product.create("1", 2);
        product.decrement(amount);
        assertEquals(expected, product.getQuantity());
    }

    @Test
    void shouldRejectNegativeInitialQuantity() {
        assertThrows(IllegalArgumentException.class, () -> Product.create("1", -1));
    }

    @Test
    void shouldRejectNegativeAdjustmentsWithoutChangingQuantity() {
        var product = Product.create("1", 2);
        assertThrows(IllegalArgumentException.class, () -> product.increment(-1));
        assertEquals(2, product.getQuantity());
        assertThrows(IllegalArgumentException.class, () -> product.decrement(-1));
        assertEquals(2, product.getQuantity());
    }

    @Test
    void shouldAllowMaximumQuantityAndRejectOverflowWithoutMutation() {
        var product = Product.create("1", Long.MAX_VALUE - 1);
        product.increment(1);
        assertEquals(Long.MAX_VALUE, product.getQuantity());
        assertThrows(ArithmeticException.class, () -> product.increment(1));
        assertEquals(Long.MAX_VALUE, product.getQuantity());
    }
}
