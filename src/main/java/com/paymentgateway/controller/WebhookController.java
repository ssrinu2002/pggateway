package com.paymentgateway.controller;

import com.paymentgateway.domain.entity.WebhookEvent;
import com.paymentgateway.domain.enums.PaymentProvider;
import com.paymentgateway.service.WebhookService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * REST API Controller for webhook endpoints
 * Each provider has its own webhook endpoint for security
 */
@Slf4j
@RestController
@RequestMapping("/api/v1/webhooks")
@RequiredArgsConstructor
public class WebhookController {

    private final WebhookService webhookService;

    /**
     * Stripe webhook endpoint
     * POST /api/v1/webhooks/stripe
     */
    @PostMapping("/stripe")
    public ResponseEntity<String> handleStripeWebhook(
            @RequestBody String payload,
            @RequestHeader("Stripe-Signature") String signature) {
        
        log.info("Received Stripe webhook");
        
        try {
            WebhookEvent event = webhookService.processWebhook(
                PaymentProvider.STRIPE, 
                payload, 
                signature
            );
            
            return ResponseEntity.ok("Webhook received: " + event.getId());
        } catch (Exception e) {
            log.error("Failed to process Stripe webhook: {}", e.getMessage());
            return ResponseEntity.badRequest().body("Webhook processing failed");
        }
    }

    /**
     * PayPal webhook endpoint
     * POST /api/v1/webhooks/paypal
     */
    @PostMapping("/paypal")
    public ResponseEntity<String> handlePayPalWebhook(
            @RequestBody String payload,
            @RequestHeader(value = "PAYPAL-TRANSMISSION-SIG", required = false) String signature) {
        
        log.info("Received PayPal webhook");
        
        try {
            WebhookEvent event = webhookService.processWebhook(
                PaymentProvider.PAYPAL, 
                payload, 
                signature
            );
            
            return ResponseEntity.ok("Webhook received: " + event.getId());
        } catch (Exception e) {
            log.error("Failed to process PayPal webhook: {}", e.getMessage());
            return ResponseEntity.badRequest().body("Webhook processing failed");
        }
    }

    /**
     * Square webhook endpoint
     * POST /api/v1/webhooks/square
     */
    @PostMapping("/square")
    public ResponseEntity<String> handleSquareWebhook(
            @RequestBody String payload,
            @RequestHeader(value = "X-Square-Signature", required = false) String signature) {
        
        log.info("Received Square webhook");
        
        try {
            WebhookEvent event = webhookService.processWebhook(
                PaymentProvider.SQUARE, 
                payload, 
                signature
            );
            
            return ResponseEntity.ok("Webhook received: " + event.getId());
        } catch (Exception e) {
            log.error("Failed to process Square webhook: {}", e.getMessage());
            return ResponseEntity.badRequest().body("Webhook processing failed");
        }
    }
}
