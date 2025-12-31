package com.paymentgateway.exception;

public class ProviderException extends PaymentException {
    private final String providerName;

    public ProviderException(String providerName, String message) {
        super(message, "PROVIDER_ERROR");
        this.providerName = providerName;
    }

    public ProviderException(String providerName, String message, Throwable cause) {
        super(message, "PROVIDER_ERROR", cause);
        this.providerName = providerName;
    }

    public String getProviderName() {
        return providerName;
    }
}
