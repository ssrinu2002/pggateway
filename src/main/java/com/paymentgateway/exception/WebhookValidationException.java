package com.paymentgateway.exception;

public class WebhookValidationException extends PaymentException {
    public WebhookValidationException(String message) {
        super(message, "WEBHOOK_VALIDATION_ERROR");
    }

    public WebhookValidationException(String message, Throwable cause) {
        super(message, "WEBHOOK_VALIDATION_ERROR", cause);
    }
}
