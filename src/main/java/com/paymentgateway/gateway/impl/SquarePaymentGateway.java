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
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.*;

/**
 * Adapter Pattern: Square Payment Gateway Implementation
 * Adapts Square API to our common PaymentGateway interface
 * 
 * Note: This is a mock implementation as Square SDK requires additional setup
 * In production, you would use the Square SDK (com.squareup.square:square)
 */
@Slf4j
@Component
public class SquarePaymentGateway implements PaymentGateway {

    private final PaymentProviderProperties.ProviderConfig config;
    private final Gson gson;

    public SquarePaymentGateway(PaymentProviderProperties properties) {
        this.config = properties.getProviders().get("square");
        this.gson = new Gson();

        if (config != null && config.isEnabled()) {
            log.info("Square gateway initialized in {} mode", config.getEnvironment());
        }
    }

    @Override
    public PaymentResponse processPayment(PaymentRequest request) {
        try {
            log.info("Processing Square payment for amount: {} {}", request.getAmount(), request.getCurrency());

            // In production, use Square SDK:
            // SquareClient client = new SquareClient.Builder()
            //     .accessToken(config.getAccessToken())
            //     .environment(Environment.SANDBOX)
            //     .build();
            //
            // CreatePaymentRequest paymentRequest = new CreatePaymentRequest.Builder(
            //     sourceId,
            //     idempotencyKey,
            //     new Money.Builder()
            //         .amount(amount)
            //         .currency(currency)
            //         .build()
            // ).build();
            //
            // CreatePaymentResponse response = client.getPaymentsApi().createPayment(paymentRequest);

            // Mock implementation
            String mockPaymentId = "sq_" + UUID.randomUUID().toString().replace("-", "");

            return PaymentResponse.builder()
                    .provider(PaymentProvider.SQUARE)
                    .providerPaymentId(mockPaymentId)
                    .amount(request.getAmount())
                    .currency(request.getCurrency())
                    .status(PaymentStatus.COMPLETED)
                    .idempotencyKey(request.getIdempotencyKey())
                    .customerEmail(request.getCustomerEmail())
                    .description(request.getDescription())
                    .build();

        } catch (Exception e) {
            log.error("Square payment failed: {}", e.getMessage(), e);
            throw new ProviderException("SQUARE", "Payment processing failed: " + e.getMessage(), e);
        }
    }

    @Override
    public PaymentResponse capturePayment(Payment payment) {
        try {
            log.info("Capturing Square payment: {}", payment.getProviderPaymentId());

            // In production, use Square SDK to capture payment
            // Square typically auto-captures, so this might not be needed

            return PaymentResponse.builder()
                    .provider(PaymentProvider.SQUARE)
                    .providerPaymentId(payment.getProviderPaymentId())
                    .amount(payment.getAmount())
                    .currency(payment.getCurrency())
                    .status(PaymentStatus.COMPLETED)
                    .build();

        } catch (Exception e) {
            log.error("Square capture failed: {}", e.getMessage(), e);
            throw new ProviderException("SQUARE", "Capture failed: " + e.getMessage(), e);
        }
    }

    @Override
    public PaymentResponse refundPayment(RefundRequest request) {
        try {
            log.info("Processing Square refund for payment: {}", request.getPaymentId());

            // In production, use Square SDK:
            // RefundPaymentRequest refundRequest = new RefundPaymentRequest.Builder(
            //     idempotencyKey,
            //     new Money.Builder()
            //         .amount(amount)
            //         .currency(currency)
            //         .build()
            // ).paymentId(paymentId).build();
            //
            // RefundPaymentResponse response = client.getRefundsApi().refundPayment(refundRequest);

            String mockRefundId = "sqr_" + UUID.randomUUID().toString().replace("-", "");

            return PaymentResponse.builder()
                    .provider(PaymentProvider.SQUARE)
                    .providerPaymentId(mockRefundId)
                    .amount(request.getAmount())
                    .status(PaymentStatus.REFUNDED)
                    .build();

        } catch (Exception e) {
            log.error("Square refund failed: {}", e.getMessage(), e);
            throw new ProviderException("SQUARE", "Refund failed: " + e.getMessage(), e);
        }
    }

    @Override
    public PaymentResponse getPaymentStatus(String providerPaymentId) {
        try {
            log.info("Getting Square payment status: {}", providerPaymentId);

            // In production, use Square SDK:
            // GetPaymentResponse response = client.getPaymentsApi().getPayment(providerPaymentId);

            return PaymentResponse.builder()
                    .provider(PaymentProvider.SQUARE)
                    .providerPaymentId(providerPaymentId)
                    .status(PaymentStatus.COMPLETED)
                    .build();

        } catch (Exception e) {
            log.error("Failed to retrieve Square payment status: {}", e.getMessage(), e);
            throw new ProviderException("SQUARE", "Status retrieval failed: " + e.getMessage(), e);
        }
    }

    @Override
    public boolean validateWebhookSignature(String payload, String signature) {
        try {
            if (config.getWebhookSignatureKey() == null) {
                log.warn("Square webhook signature key not configured");
                return false;
            }

            // Square uses HMAC-SHA256 for webhook validation
            Mac mac = Mac.getInstance("HmacSHA256");
            SecretKeySpec secretKeySpec = new SecretKeySpec(
                    config.getWebhookSignatureKey().getBytes(StandardCharsets.UTF_8),
                    "HmacSHA256"
            );
            mac.init(secretKeySpec);

            byte[] hash = mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
            String calculatedSignature = Base64.getEncoder().encodeToString(hash);

            return calculatedSignature.equals(signature);

        } catch (Exception e) {
            log.error("Square webhook validation failed: {}", e.getMessage());
            return false;
        }
    }

    @Override
    public boolean isAvailable() {
        return config != null && config.isEnabled();
    }
}
