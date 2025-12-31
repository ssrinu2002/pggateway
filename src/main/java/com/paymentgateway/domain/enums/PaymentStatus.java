package com.paymentgateway.domain.enums;

public enum PaymentStatus {
    PENDING,
    PROCESSING,
    AUTHORIZED,
    CAPTURED,
    COMPLETED,
    FAILED,
    CANCELLED,
    REFUNDED,
    PARTIALLY_REFUNDED
}
