package com.example.centralinventory.application.port.out;

public class DuplicateSkuException extends RuntimeException {

    public DuplicateSkuException(Throwable cause) {
        super(cause);
    }
}
