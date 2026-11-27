package com.retailmanagement.exception;

import org.springframework.http.HttpStatus;

public class InsufficientStockException extends ApiException {
    public InsufficientStockException(String product, int available, int requested) {
        super(HttpStatus.CONFLICT, "INSUFFICIENT_STOCK",
                "Insufficient stock for '" + product + "': available " + available + ", requested " + requested);
    }
}
