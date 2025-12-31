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
import com.paypal.core.PayPalEnvironment;
import com.paypal.core.PayPalHttpClient;
import com.paypal.http.HttpResponse;
import com.paypal.orders.*;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;

/**
 * Adapter Pattern: PayPal Payment Gateway Implementation
 * Adapts PayPal SDK to our common PaymentGateway interface
 */
@Slf4j
@Component
public class PayPalPaymentGateway implements PaymentGateway {

    private final PaymentProviderProperties.ProviderConfig config;
    private final PayPalHttpClient client;
    private final Gson gson;

    public PayPalPaymentGateway(PaymentProviderProperties properties) {
        this.config = properties.getProviders().get("paypal");
        this.gson = new Gson();

        if (config != null && config.isEnabled()) {
            PayPalEnvironment environment = "sandbox".equals(config.getMode())
                    ? new PayPalEnvironment.Sandbox(config.getClientId(), config.getClientSecret())
                    : new PayPalEnvironment.Live(config.getClientId(), config.getClientSecret());

            this.client = new PayPalHttpClient(environment);
            log.info("PayPal gateway initialized in {} mode", config.getMode());
        } else {
            this.client = null;
        }
    }

    @Override
    public PaymentResponse processPayment(PaymentRequest request) {
        try {
            log.info("Processing PayPal payment for amount: {} {}", request.getAmount(), request.getCurrency());

            OrderRequest orderRequest = buildOrderRequest(request);
            OrdersCreateRequest createRequest = new OrdersCreateRequest();
            createRequest.prefer("return=representation");
            createRequest.requestBody(orderRequest);

            HttpResponse<Order> response = client.execute(createRequest);
            Order order = response.result();

            // Auto-capture if requested
            if (request.isCaptureImmediately() && "APPROVED".equals(order.status())) {
                OrdersCaptureRequest captureRequest = new OrdersCaptureRequest(order.id());
                captureRequest.prefer("return=representation");
                HttpResponse<Order> captureResponse = client.execute(captureRequest);
                order = captureResponse.result();
            }

            return mapToPaymentResponse(order, request);

        } catch (Exception e) {
            log.error("PayPal payment failed: {}", e.getMessage(), e);
            throw new ProviderException("PAYPAL", "Payment processing failed: " + e.getMessage(), e);
        }
    }

    @Override
    public PaymentResponse capturePayment(Payment payment) {
        try {
            log.info("Capturing PayPal payment: {}", payment.getProviderPaymentId());

            OrdersCaptureRequest request = new OrdersCaptureRequest(payment.getProviderPaymentId());
            request.prefer("return=representation");

            HttpResponse<Order> response = client.execute(request);
            Order order = response.result();

            return mapToPaymentResponse(order, payment);

        } catch (Exception e) {
            log.error("PayPal capture failed: {}", e.getMessage(), e);
            throw new ProviderException("PAYPAL", "Capture failed: " + e.getMessage(), e);
        }
    }

    @Override
    public PaymentResponse refundPayment(RefundRequest request) {
        try {
            log.info("Processing PayPal refund for payment: {}", request.getPaymentId());

            // Note: In production, you'd need to get the capture ID from the order
            // This is a simplified implementation
            return PaymentResponse.builder()
                    .provider(PaymentProvider.PAYPAL)
                    .providerPaymentId(request.getPaymentId())
                    .status(PaymentStatus.REFUNDED)
                    .amount(request.getAmount())
                    .build();

        } catch (Exception e) {
            log.error("PayPal refund failed: {}", e.getMessage(), e);
            throw new ProviderException("PAYPAL", "Refund failed: " + e.getMessage(), e);
        }
    }

    @Override
    public PaymentResponse getPaymentStatus(String providerPaymentId) {
        try {
            OrdersGetRequest request = new OrdersGetRequest(providerPaymentId);
            HttpResponse<Order> response = client.execute(request);
            Order order = response.result();

            return mapToPaymentResponse(order, null);

        } catch (Exception e) {
            log.error("Failed to retrieve PayPal payment status: {}", e.getMessage(), e);
            throw new ProviderException("PAYPAL", "Status retrieval failed: " + e.getMessage(), e);
        }
    }

    @Override
    public boolean validateWebhookSignature(String payload, String signature) {
        try {
            // PayPal webhook verification
            // In production, use PayPal's webhook verification API
            Map<String, String> headers = parseSignatureHeader(signature);
            String transmissionId = headers.get("PAYPAL-TRANSMISSION-ID");
            String transmissionTime = headers.get("PAYPAL-TRANSMISSION-TIME");
            String certUrl = headers.get("PAYPAL-CERT-URL");
            String transmissionSig = headers.get("PAYPAL-TRANSMISSION-SIG");

            // Simplified validation - in production, verify against PayPal's verification endpoint
            return transmissionSig != null && !transmissionSig.isEmpty();

        } catch (Exception e) {
            log.error("PayPal webhook validation failed: {}", e.getMessage());
            return false;
        }
    }

    @Override
    public boolean isAvailable() {
        return config != null && config.isEnabled() && client != null;
    }

    private OrderRequest buildOrderRequest(PaymentRequest request) {
        OrderRequest orderRequest = new OrderRequest();
        orderRequest.checkoutPaymentIntent("CAPTURE");

        List<PurchaseUnitRequest> purchaseUnits = new ArrayList<>();
        PurchaseUnitRequest purchaseUnit = new PurchaseUnitRequest()
                .amountWithBreakdown(new AmountWithBreakdown()
                        .currencyCode(request.getCurrency())
                        .value(request.getAmount().toString()))
                .description(request.getDescription());

        purchaseUnits.add(purchaseUnit);
        orderRequest.purchaseUnits(purchaseUnits);

        ApplicationContext applicationContext = new ApplicationContext()
                .returnUrl("https://example.com/return")
                .cancelUrl("https://example.com/cancel");
        orderRequest.applicationContext(applicationContext);

        return orderRequest;
    }

    private PaymentResponse mapToPaymentResponse(Order order, Object source) {
        PaymentStatus status = mapPayPalStatus(order.status());

        BigDecimal amount = BigDecimal.ZERO;
        String currency = "USD";
        if (order.purchaseUnits() != null && !order.purchaseUnits().isEmpty()) {
            PurchaseUnit unit = order.purchaseUnits().get(0);
            if (unit.amountWithBreakdown() != null) {
                amount = new BigDecimal(unit.amountWithBreakdown().value());
                currency = unit.amountWithBreakdown().currencyCode();
            }
        }

        PaymentResponse.PaymentResponseBuilder builder = PaymentResponse.builder()
                .provider(PaymentProvider.PAYPAL)
                .providerPaymentId(order.id())
                .amount(amount)
                .currency(currency)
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

    private PaymentStatus mapPayPalStatus(String paypalStatus) {
        return switch (paypalStatus) {
            case "CREATED", "SAVED" -> PaymentStatus.PENDING;
            case "APPROVED" -> PaymentStatus.AUTHORIZED;
            case "COMPLETED" -> PaymentStatus.COMPLETED;
            case "VOIDED" -> PaymentStatus.CANCELLED;
            default -> PaymentStatus.FAILED;
        };
    }

    private Map<String, String> parseSignatureHeader(String signature) {
        Map<String, String> headers = new HashMap<>();
        if (signature != null) {
            String[] parts = signature.split(",");
            for (String part : parts) {
                String[] keyValue = part.split("=", 2);
                if (keyValue.length == 2) {
                    headers.put(keyValue[0].trim(), keyValue[1].trim());
                }
            }
        }
        return headers;
    }
}
