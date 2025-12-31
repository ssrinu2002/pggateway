package com.paymentgateway.gateway;

import com.paymentgateway.domain.dto.PaymentRequest;
import com.paymentgateway.domain.dto.PaymentResponse;
import com.paymentgateway.domain.dto.RefundRequest;
import com.paymentgateway.domain.entity.Payment;

/**
 * Strategy Pattern: Payment Gateway Interface
 * This interface defines the contract that all payment providers must implement.
 * It allows for seamless switching between different payment providers.
 */
public interface PaymentGateway {

    /**
     * Process a payment through the provider
     * @param request Payment request details
     * @return Payment response with provider-specific payment ID
     */
    PaymentResponse processPayment(PaymentRequest request);

    /**
     * Capture a previously authorized payment
     * @param payment Payment to capture
     * @return Updated payment response
     */
    PaymentResponse capturePayment(Payment payment);

    /**
     * Refund a payment
     * @param request Refund request details
     * @return Refund response
     */
    PaymentResponse refundPayment(RefundRequest request);

    /**
     * Get payment status from provider
     * @param providerPaymentId Provider's payment ID
     * @return Current payment status
     */
    PaymentResponse getPaymentStatus(String providerPaymentId);

    /**
     * Validate webhook signature
     * @param payload Webhook payload
     * @param signature Signature header
     * @return true if valid, false otherwise
     */
    boolean validateWebhookSignature(String payload, String signature);

    /**
     * Check if this gateway is available
     * @return true if available, false otherwise
     */
    boolean isAvailable();
}
