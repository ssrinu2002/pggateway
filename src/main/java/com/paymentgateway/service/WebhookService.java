package com.paymentgateway.service;

import com.google.gson.Gson;
import com.paymentgateway.domain.entity.WebhookEvent;
import com.paymentgateway.domain.enums.PaymentProvider;
import com.paymentgateway.exception.WebhookValidationException;
import com.paymentgateway.gateway.PaymentGateway;
import com.paymentgateway.gateway.PaymentGatewayFactory;
import com.paymentgateway.repository.WebhookEventRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.Optional;

/**
 * Service for handling and validating webhooks from payment providers
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class WebhookService {

    private final WebhookEventRepository webhookEventRepository;
    private final PaymentGatewayFactory gatewayFactory;
    private final Gson gson;

    /**
     * Process incoming webhook from payment provider
     * @param provider The payment provider
     * @param payload The webhook payload
     * @param signature The webhook signature for validation
     * @return The stored webhook event
     */
    @Transactional
    public WebhookEvent processWebhook(PaymentProvider provider, String payload, String signature) {
        log.info("Processing webhook from provider: {}", provider);

        // Validate webhook signature
        PaymentGateway gateway = gatewayFactory.getGateway(provider);
        if (!gateway.validateWebhookSignature(payload, signature)) {
            log.error("Webhook signature validation failed for provider: {}", provider);
            throw new WebhookValidationException("Invalid webhook signature");
        }

        // Parse webhook payload
        Map<String, Object> payloadMap = gson.fromJson(payload, Map.class);
        String eventId = extractEventId(provider, payloadMap);
        String eventType = extractEventType(provider, payloadMap);

        // Check for duplicate webhook (idempotency)
        Optional<WebhookEvent> existing = webhookEventRepository
            .findByProviderAndProviderEventId(provider, eventId);

        if (existing.isPresent()) {
            log.info("Webhook already processed: {} - {}", provider, eventId);
            return existing.get();
        }

        // Store webhook event
        WebhookEvent event = WebhookEvent.builder()
            .provider(provider)
            .providerEventId(eventId)
            .eventType(eventType)
            .payload(payload)
            .processed(false)
            .build();

        event = webhookEventRepository.save(event);
        log.info("Webhook event stored: {} - {} - {}", provider, eventId, eventType);

        // Process webhook asynchronously
        processWebhookAsync(event);

        return event;
    }

    /**
     * Process webhook event asynchronously
     */
    @Async
    @Transactional
    public void processWebhookAsync(WebhookEvent event) {
        try {
            log.info("Processing webhook event asynchronously: {}", event.getId());

            // Parse payload and handle based on event type
            Map<String, Object> payload = gson.fromJson(event.getPayload(), Map.class);

            switch (event.getProvider()) {
                case STRIPE:
                    handleStripeWebhook(event, payload);
                    break;
                case PAYPAL:
                    handlePayPalWebhook(event, payload);
                    break;
                case SQUARE:
                    handleSquareWebhook(event, payload);
                    break;
            }

            // Mark as processed
            event.setProcessed(true);
            event.setProcessedAt(LocalDateTime.now());
            webhookEventRepository.save(event);

            log.info("Webhook event processed successfully: {}", event.getId());

        } catch (Exception e) {
            log.error("Failed to process webhook event {}: {}", event.getId(), e.getMessage(), e);
            event.setProcessingError(e.getMessage());
            webhookEventRepository.save(event);
        }
    }

    private void handleStripeWebhook(WebhookEvent event, Map<String, Object> payload) {
        String eventType = event.getEventType();
        log.info("Handling Stripe webhook event: {}", eventType);

        // Handle different Stripe event types
        switch (eventType) {
            case "payment_intent.succeeded":
                log.info("Payment intent succeeded");
                // Update payment status in database
                break;
            case "payment_intent.payment_failed":
                log.info("Payment intent failed");
                // Update payment status and notify customer
                break;
            case "charge.refunded":
                log.info("Charge refunded");
                // Update refund status
                break;
            default:
                log.debug("Unhandled Stripe event type: {}", eventType);
        }
    }

    private void handlePayPalWebhook(WebhookEvent event, Map<String, Object> payload) {
        String eventType = event.getEventType();
        log.info("Handling PayPal webhook event: {}", eventType);

        // Handle different PayPal event types
        switch (eventType) {
            case "PAYMENT.CAPTURE.COMPLETED":
                log.info("Payment capture completed");
                break;
            case "PAYMENT.CAPTURE.DENIED":
                log.info("Payment capture denied");
                break;
            case "PAYMENT.CAPTURE.REFUNDED":
                log.info("Payment capture refunded");
                break;
            default:
                log.debug("Unhandled PayPal event type: {}", eventType);
        }
    }

    private void handleSquareWebhook(WebhookEvent event, Map<String, Object> payload) {
        String eventType = event.getEventType();
        log.info("Handling Square webhook event: {}", eventType);

        // Handle different Square event types
        switch (eventType) {
            case "payment.created":
                log.info("Payment created");
                break;
            case "payment.updated":
                log.info("Payment updated");
                break;
            case "refund.created":
                log.info("Refund created");
                break;
            default:
                log.debug("Unhandled Square event type: {}", eventType);
        }
    }

    /**
     * Extract event ID from webhook payload based on provider
     */
    private String extractEventId(PaymentProvider provider, Map<String, Object> payload) {
        return switch (provider) {
            case STRIPE -> (String) payload.get("id");
            case PAYPAL -> (String) payload.get("id");
            case SQUARE -> (String) ((Map<String, Object>) payload.get("data")).get("id");
        };
    }

    /**
     * Extract event type from webhook payload based on provider
     */
    private String extractEventType(PaymentProvider provider, Map<String, Object> payload) {
        return switch (provider) {
            case STRIPE -> (String) payload.get("type");
            case PAYPAL -> (String) payload.get("event_type");
            case SQUARE -> (String) payload.get("type");
        };
    }
}
