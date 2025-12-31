package com.paymentgateway.gateway.impl;

import com.google.gson.Gson;
import com.paymentgateway.config.PaymentProviderProperties;
import com.paymentgateway.domain.dto.PaymentRequest;
import com.paymentgateway.domain.dto.PaymentResponse;
import com.paymentgateway.domain.dto.RefundRequest;
import com.paymentgateway.domain.entity.Payment;
import com.paymentgateway.domain.enums.PaymentProvider;
import com.paymentgateway.domain.enums.PaymentStatus;
import com.paymentgateway.exception.ProviderException;
import com.paymentgateway.gateway.PaymentGateway;
import com.stripe.Stripe;
import com.stripe.exception.StripeException;
import com.stripe.model.Charge;
import com.stripe.model.PaymentIntent;
import com.stripe.model.Refund;
import com.stripe.net.Webhook;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;

/**
 * Adapter Pattern: Stripe Payment Gateway Implementation
 * Adapts Stripe API to our common PaymentGateway interface
 */
@Slf4j
@Component
public class StripePaymentGateway implements PaymentGateway {

    private final PaymentProviderProperties.ProviderConfig config;
    private final Gson gson;

    public StripePaymentGateway(PaymentProviderProperties properties) {
        this.config = properties.getProviders().get("stripe");
        this.gson = new Gson();
        if (config != null && config.isEnabled()) {
            Stripe.apiKey = config.getApiKey();
            log.info("Stripe gateway initialized");
        }
    }

    @Override
    public PaymentResponse processPayment(PaymentRequest request) {
        try {
            log.info("Processing Stripe payment for amount: {} {}", request.getAmount(), request.getCurrency());

            Map<String, Object> params = new HashMap<>();
            params.put("amount", request.getAmount().multiply(java.math.BigDecimal.valueOf(100)).longValue());
            params.put("currency", request.getCurrency().toLowerCase());
            params.put("description", request.getDescription());

            if (request.getCustomerEmail() != null) {
                params.put("receipt_email", request.getCustomerEmail());
            }

            Map<String, String> metadata = new HashMap<>();
            metadata.put("idempotency_key", request.getIdempotencyKey());
            if (request.getMetadata() != null) {
                metadata.putAll(request.getMetadata());
            }
            params.put("metadata", metadata);

            // Use PaymentIntent for modern approach
            params.put("confirm", true);
            params.put("automatic_payment_methods", Map.of("enabled", true, "allow_redirects", "never"));

            PaymentIntent intent = PaymentIntent.create(params);

            return mapToPaymentResponse(intent, request);

        } catch (StripeException e) {
            log.error("Stripe payment failed: {}", e.getMessage(), e);
            throw new ProviderException("STRIPE", "Payment processing failed: " + e.getMessage(), e);
        }
    }

    @Override
    public PaymentResponse capturePayment(Payment payment) {
        try {
            log.info("Capturing Stripe payment: {}", payment.getProviderPaymentId());

            PaymentIntent intent = PaymentIntent.retrieve(payment.getProviderPaymentId());
            intent = intent.capture();

            return mapToPaymentResponse(intent, payment);

        } catch (StripeException e) {
            log.error("Stripe capture failed: {}", e.getMessage(), e);
            throw new ProviderException("STRIPE", "Capture failed: " + e.getMessage(), e);
        }
    }

    @Override
    public PaymentResponse refundPayment(RefundRequest request) {
        try {
            log.info("Processing Stripe refund for payment: {}", request.getPaymentId());

            Map<String, Object> params = new HashMap<>();
            params.put("payment_intent", request.getPaymentId());
            params.put("amount", request.getAmount().multiply(java.math.BigDecimal.valueOf(100)).longValue());

            if (request.getReason() != null) {
                params.put("reason", request.getReason());
            }

            Map<String, String> metadata = new HashMap<>();
            metadata.put("idempotency_key", request.getIdempotencyKey());
            params.put("metadata", metadata);

            Refund refund = Refund.create(params);

            return PaymentResponse.builder()
                    .providerPaymentId(refund.getPaymentIntent())
                    .status(PaymentStatus.REFUNDED)
                    .amount(request.getAmount())
                    .build();

        } catch (StripeException e) {
            log.error("Stripe refund failed: {}", e.getMessage(), e);
            throw new ProviderException("STRIPE", "Refund failed: " + e.getMessage(), e);
        }
    }

    @Override
    public PaymentResponse getPaymentStatus(String providerPaymentId) {
        try {
            PaymentIntent intent = PaymentIntent.retrieve(providerPaymentId);
            return mapToPaymentResponse(intent, null);
        } catch (StripeException e) {
            log.error("Failed to retrieve Stripe payment status: {}", e.getMessage(), e);
            throw new ProviderException("STRIPE", "Status retrieval failed: " + e.getMessage(), e);
        }
    }

    @Override
    public boolean validateWebhookSignature(String payload, String signature) {
        try {
            Webhook.constructEvent(payload, signature, config.getWebhookSecret());
            return true;
        } catch (Exception e) {
            log.error("Stripe webhook validation failed: {}", e.getMessage());
            return false;
        }
    }

    @Override
    public boolean isAvailable() {
        return config != null && config.isEnabled();
    }

    private PaymentResponse mapToPaymentResponse(PaymentIntent intent, Object source) {
        PaymentStatus status = mapStripeStatus(intent.getStatus());

        PaymentResponse.PaymentResponseBuilder builder = PaymentResponse.builder()
                .provider(PaymentProvider.STRIPE)
                .providerPaymentId(intent.getId())
                .amount(java.math.BigDecimal.valueOf(intent.getAmount()).divide(java.math.BigDecimal.valueOf(100)))
                .currency(intent.getCurrency().toUpperCase())
                .status(status);

        if (source instanceof PaymentRequest) {
            PaymentRequest req = (PaymentRequest) source;
            builder.idempotencyKey(req.getIdempotencyKey())
                   .customerEmail(req.getCustomerEmail())
                   .description(req.getDescription());
        } else if (source instanceof Payment) {
            Payment pmt = (Payment) source;
            builder.idempotencyKey(pmt.getIdempotencyKey())
                   .customerEmail(pmt.getCustomerEmail())
                   .description(pmt.getDescription());
        }

        return builder.build();
    }

    private PaymentStatus mapStripeStatus(String stripeStatus) {
        return switch (stripeStatus) {
            case "requires_payment_method", "requires_confirmation" -> PaymentStatus.PENDING;
            case "processing" -> PaymentStatus.PROCESSING;
            case "requires_capture" -> PaymentStatus.AUTHORIZED;
            case "succeeded" -> PaymentStatus.COMPLETED;
            case "canceled" -> PaymentStatus.CANCELLED;
            default -> PaymentStatus.FAILED;
        };
    }
}
