package com.paymentgateway.controller;

import com.paymentgateway.domain.dto.PaymentRequest;
import com.paymentgateway.domain.dto.PaymentResponse;
import com.paymentgateway.domain.dto.RefundRequest;
import com.paymentgateway.service.PaymentService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * REST API Controller for payment operations
 */
@Slf4j
@RestController
@RequestMapping("/api/v1/payments")
@RequiredArgsConstructor
public class PaymentController {

    private final PaymentService paymentService;

    /**
     * Process a new payment
     * POST /api/v1/payments
     */
    @PostMapping
    public ResponseEntity<PaymentResponse> createPayment(
            @Valid @RequestBody PaymentRequest request) {
        log.info("Received payment request for provider: {}", request.getProvider());
        
        PaymentResponse response = paymentService.processPayment(request);
        
        return ResponseEntity
            .status(HttpStatus.CREATED)
            .body(response);
    }

    /**
     * Get payment details by ID
     * GET /api/v1/payments/{id}
     */
    @GetMapping("/{id}")
    public ResponseEntity<PaymentResponse> getPayment(@PathVariable Long id) {
        log.info("Fetching payment: {}", id);
        
        PaymentResponse response = paymentService.getPayment(id);
        
        return ResponseEntity.ok(response);
    }

    /**
     * Capture an authorized payment
     * POST /api/v1/payments/{id}/capture
     */
    @PostMapping("/{id}/capture")
    public ResponseEntity<PaymentResponse> capturePayment(@PathVariable Long id) {
        log.info("Capturing payment: {}", id);
        
        PaymentResponse response = paymentService.capturePayment(id);
        
        return ResponseEntity.ok(response);
    }

    /**
     * Refund a payment
     * POST /api/v1/payments/refund
     */
    @PostMapping("/refund")
    public ResponseEntity<PaymentResponse> refundPayment(
            @Valid @RequestBody RefundRequest request) {
        log.info("Processing refund for payment: {}", request.getPaymentId());
        
        PaymentResponse response = paymentService.refundPayment(request);
        
        return ResponseEntity.ok(response);
    }
}
