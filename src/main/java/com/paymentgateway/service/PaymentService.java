package com.paymentgateway.service;

import com.google.gson.Gson;
import com.paymentgateway.domain.dto.PaymentRequest;
import com.paymentgateway.domain.dto.PaymentResponse;
import com.paymentgateway.domain.dto.RefundRequest;
import com.paymentgateway.domain.entity.Payment;
import com.paymentgateway.domain.entity.Transaction;
import com.paymentgateway.domain.enums.PaymentStatus;
import com.paymentgateway.domain.enums.TransactionType;
import com.paymentgateway.exception.IdempotencyException;
import com.paymentgateway.exception.PaymentException;
import com.paymentgateway.gateway.PaymentGateway;
import com.paymentgateway.gateway.PaymentGatewayFactory;
import com.paymentgateway.repository.PaymentRepository;
import com.paymentgateway.repository.TransactionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.retry.annotation.Backoff;
import org.springframework.retry.annotation.Recover;
import org.springframework.retry.annotation.Retryable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Optional;

/**
 * Main service for processing payments with retry logic and idempotency
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PaymentService {

    private final PaymentRepository paymentRepository;
    private final TransactionRepository transactionRepository;
    private final PaymentGatewayFactory gatewayFactory;
    private final IdempotencyService idempotencyService;
    private final Gson gson;

    /**
     * Process a payment with automatic retry logic
     * Uses @Retryable for automatic retry on transient failures
     */
    @Transactional
    @Retryable(
        retryFor = {PaymentException.class},
        maxAttempts = 3,
        backoff = @Backoff(delay = 1000, multiplier = 2.0, maxDelay = 10000)
    )
    public PaymentResponse processPayment(PaymentRequest request) {
        log.info("Processing payment with idempotency key: {}", request.getIdempotencyKey());

        // Check idempotency
        Optional<var> existingResult = idempotencyService.checkIdempotency(
            request.getIdempotencyKey(), 
            request
        );
        
        if (existingResult.isPresent()) {
            PaymentResponse cachedResponse = gson.fromJson(
                existingResult.get().getResponseData(), 
                PaymentResponse.class
            );
            log.info("Returning cached response for idempotency key: {}", request.getIdempotencyKey());
            return cachedResponse;
        }

        // Check if payment already exists with this key
        Optional<Payment> existingPayment = paymentRepository
            .findByIdempotencyKey(request.getIdempotencyKey());
        
        if (existingPayment.isPresent()) {
            return mapToResponse(existingPayment.get());
        }

        // Create payment record
        Payment payment = Payment.builder()
            .idempotencyKey(request.getIdempotencyKey())
            .provider(request.getProvider())
            .amount(request.getAmount())
            .currency(request.getCurrency())
            .status(PaymentStatus.PENDING)
            .customerEmail(request.getCustomerEmail())
            .customerId(request.getCustomerId())
            .description(request.getDescription())
            .metadata(gson.toJson(request.getMetadata()))
            .retryCount(0)
            .build();

        payment = paymentRepository.save(payment);

        try {
            // Get appropriate gateway and process payment
            PaymentGateway gateway = gatewayFactory.getGateway(request.getProvider());
            PaymentResponse response = gateway.processPayment(request);

            // Update payment with provider response
            payment.setProviderPaymentId(response.getProviderPaymentId());
            payment.setStatus(response.getStatus());
            payment = paymentRepository.save(payment);

            // Record transaction
            recordTransaction(payment, TransactionType.CHARGE, true, null, request, response);

            // Store idempotency result
            idempotencyService.storeResult(
                request.getIdempotencyKey(), 
                request, 
                response, 
                200
            );

            log.info("Payment processed successfully: {}", payment.getId());
            return mapToResponse(payment);

        } catch (Exception e) {
            log.error("Payment processing failed: {}", e.getMessage(), e);
            
            // Update payment status
            payment.setStatus(PaymentStatus.FAILED);
            payment.setErrorCode("PROCESSING_ERROR");
            payment.setErrorMessage(e.getMessage());
            payment.setRetryCount(payment.getRetryCount() + 1);
            paymentRepository.save(payment);

            // Record failed transaction
            recordTransaction(payment, TransactionType.CHARGE, false, e.getMessage(), request, null);

            throw new PaymentException("Payment processing failed: " + e.getMessage(), e);
        }
    }

    /**
     * Capture a previously authorized payment
     */
    @Transactional
    @Retryable(
        retryFor = {PaymentException.class},
        maxAttempts = 3,
        backoff = @Backoff(delay = 1000, multiplier = 2.0)
    )
    public PaymentResponse capturePayment(Long paymentId) {
        Payment payment = paymentRepository.findById(paymentId)
            .orElseThrow(() -> new PaymentException("Payment not found: " + paymentId));

        if (payment.getStatus() != PaymentStatus.AUTHORIZED) {
            throw new PaymentException("Payment is not in AUTHORIZED status");
        }

        try {
            PaymentGateway gateway = gatewayFactory.getGateway(payment.getProvider());
            PaymentResponse response = gateway.capturePayment(payment);

            payment.setStatus(response.getStatus());
            payment = paymentRepository.save(payment);

            recordTransaction(payment, TransactionType.CAPTURE, true, null, null, response);

            log.info("Payment captured successfully: {}", payment.getId());
            return mapToResponse(payment);

        } catch (Exception e) {
            log.error("Payment capture failed: {}", e.getMessage(), e);
            
            payment.setStatus(PaymentStatus.FAILED);
            payment.setErrorMessage(e.getMessage());
            paymentRepository.save(payment);

            recordTransaction(payment, TransactionType.CAPTURE, false, e.getMessage(), null, null);

            throw new PaymentException("Capture failed: " + e.getMessage(), e);
        }
    }

    /**
     * Refund a payment
     */
    @Transactional
    @Retryable(
        retryFor = {PaymentException.class},
        maxAttempts = 3,
        backoff = @Backoff(delay = 1000, multiplier = 2.0)
    )
    public PaymentResponse refundPayment(RefundRequest request) {
        Payment payment = paymentRepository
            .findByProviderAndProviderPaymentId(null, request.getPaymentId())
            .orElseThrow(() -> new PaymentException("Payment not found: " + request.getPaymentId()));

        if (payment.getStatus() != PaymentStatus.COMPLETED 
            && payment.getStatus() != PaymentStatus.CAPTURED) {
            throw new PaymentException("Payment cannot be refunded in current status: " + payment.getStatus());
        }

        try {
            PaymentGateway gateway = gatewayFactory.getGateway(payment.getProvider());
            PaymentResponse response = gateway.refundPayment(request);

            payment.setStatus(PaymentStatus.REFUNDED);
            payment = paymentRepository.save(payment);

            recordTransaction(payment, TransactionType.REFUND, true, null, request, response);

            log.info("Payment refunded successfully: {}", payment.getId());
            return mapToResponse(payment);

        } catch (Exception e) {
            log.error("Payment refund failed: {}", e.getMessage(), e);
            recordTransaction(payment, TransactionType.REFUND, false, e.getMessage(), request, null);
            throw new PaymentException("Refund failed: " + e.getMessage(), e);
        }
    }

    /**
     * Get payment by ID
     */
    public PaymentResponse getPayment(Long paymentId) {
        Payment payment = paymentRepository.findById(paymentId)
            .orElseThrow(() -> new PaymentException("Payment not found: " + paymentId));
        return mapToResponse(payment);
    }

    /**
     * Recovery method called when all retries are exhausted
     */
    @Recover
    public PaymentResponse recover(PaymentException e, PaymentRequest request) {
        log.error("All retry attempts exhausted for payment: {}", request.getIdempotencyKey());
        
        return PaymentResponse.builder()
            .idempotencyKey(request.getIdempotencyKey())
            .status(PaymentStatus.FAILED)
            .errorCode("MAX_RETRIES_EXCEEDED")
            .errorMessage("Payment failed after maximum retry attempts: " + e.getMessage())
            .build();
    }

    /**
     * Record a transaction in the audit log
     */
    private void recordTransaction(Payment payment, TransactionType type, boolean successful, 
                                   String errorMessage, Object request, Object response) {
        Transaction transaction = Transaction.builder()
            .payment(payment)
            .provider(payment.getProvider())
            .type(type)
            .amount(payment.getAmount())
            .currency(payment.getCurrency())
            .successful(successful)
            .errorMessage(errorMessage)
            .requestPayload(request != null ? gson.toJson(request) : null)
            .responsePayload(response != null ? gson.toJson(response) : null)
            .build();

        transactionRepository.save(transaction);
    }

    /**
     * Map Payment entity to PaymentResponse DTO
     */
    private PaymentResponse mapToResponse(Payment payment) {
        return PaymentResponse.builder()
            .id(payment.getId())
            .idempotencyKey(payment.getIdempotencyKey())
            .provider(payment.getProvider())
            .providerPaymentId(payment.getProviderPaymentId())
            .amount(payment.getAmount())
            .currency(payment.getCurrency())
            .status(payment.getStatus())
            .customerEmail(payment.getCustomerEmail())
            .description(payment.getDescription())
            .errorCode(payment.getErrorCode())
            .errorMessage(payment.getErrorMessage())
            .createdAt(payment.getCreatedAt())
            .updatedAt(payment.getUpdatedAt())
            .build();
    }
}
