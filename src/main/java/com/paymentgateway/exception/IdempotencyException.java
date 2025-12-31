package com.paymentgateway.exception;

public class IdempotencyException extends PaymentException {
    public IdempotencyException(String message) {
        super(message, "IDEMPOTENCY_ERROR");
    }

    public IdempotencyException(String message, Throwable cause) {
        super(message, "IDEMPOTENCY_ERROR", cause);
    }
}
