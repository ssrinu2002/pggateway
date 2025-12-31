package com.paymentgateway.service;

import com.paymentgateway.domain.entity.Payment;
import com.paymentgateway.domain.entity.ReconciliationRecord;
import com.paymentgateway.domain.enums.PaymentProvider;
import com.paymentgateway.domain.enums.ReconciliationStatus;
import com.paymentgateway.gateway.PaymentGateway;
import com.paymentgateway.gateway.PaymentGatewayFactory;
import com.paymentgateway.repository.PaymentRepository;
import com.paymentgateway.repository.ReconciliationRecordRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

/**
 * Service for reconciling payments with payment provider records
 * Detects discrepancies between our records and provider records
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ReconciliationService {

    private final PaymentRepository paymentRepository;
    private final ReconciliationRecordRepository reconciliationRepository;
    private final PaymentGatewayFactory gatewayFactory;

    /**
     * Run daily reconciliation for all providers
     * Scheduled to run daily at 2 AM (configurable via application.yml)
     */
    @Scheduled(cron = "${payment.reconciliation.cron}")
    @Transactional
    public void runDailyReconciliation() {
        if (!isReconciliationEnabled()) {
            log.info("Reconciliation is disabled");
            return;
        }

        log.info("Starting daily reconciliation process");

        LocalDate yesterday = LocalDate.now().minusDays(1);
        LocalDateTime startOfDay = yesterday.atStartOfDay();
        LocalDateTime endOfDay = yesterday.atTime(LocalTime.MAX);

        // Reconcile for each provider
        for (PaymentProvider provider : PaymentProvider.values()) {
            try {
                reconcileProvider(provider, startOfDay, endOfDay);
            } catch (Exception e) {
                log.error("Reconciliation failed for provider {}: {}", provider, e.getMessage(), e);
            }
        }

        log.info("Daily reconciliation process completed");
    }

    /**
     * Reconcile payments for a specific provider and date range
     */
    @Transactional
    public void reconcileProvider(PaymentProvider provider, LocalDateTime start, LocalDateTime end) {
        log.info("Reconciling {} payments from {} to {}", provider, start, end);

        try {
            PaymentGateway gateway = gatewayFactory.getGateway(provider);
            
            if (!gateway.isAvailable()) {
                log.warn("Gateway {} is not available, skipping reconciliation", provider);
                return;
            }

            // Get our payments for the period
            List<Payment> ourPayments = paymentRepository
                .findByProviderAndCreatedAtBetween(provider, start, end);

            log.info("Found {} payments to reconcile for {}", ourPayments.size(), provider);

            for (Payment payment : ourPayments) {
                try {
                    reconcilePayment(payment, gateway);
                } catch (Exception e) {
                    log.error("Failed to reconcile payment {}: {}", payment.getId(), e.getMessage());
                    
                    // Create reconciliation record for error
                    createReconciliationRecord(
                        provider,
                        payment.getProviderPaymentId(),
                        payment,
                        ReconciliationStatus.PENDING,
                        payment.getAmount(),
                        null,
                        "Error during reconciliation: " + e.getMessage()
                    );
                }
            }

        } catch (Exception e) {
            log.error("Error during provider reconciliation for {}: {}", provider, e.getMessage(), e);
        }
    }

    /**
     * Reconcile a single payment
     */
    private void reconcilePayment(Payment payment, PaymentGateway gateway) {
        if (payment.getProviderPaymentId() == null) {
            log.warn("Payment {} has no provider payment ID, skipping", payment.getId());
            return;
        }

        try {
            // Fetch payment status from provider
            var providerPayment = gateway.getPaymentStatus(payment.getProviderPaymentId());

            // Compare amounts
            BigDecimal ourAmount = payment.getAmount();
            BigDecimal providerAmount = providerPayment.getAmount();

            ReconciliationStatus status;
            BigDecimal discrepancy = BigDecimal.ZERO;
            String notes = null;

            if (ourAmount.compareTo(providerAmount) == 0 
                && payment.getStatus() == providerPayment.getStatus()) {
                status = ReconciliationStatus.MATCHED;
                notes = "Payment reconciled successfully";
            } else if (ourAmount.compareTo(providerAmount) != 0) {
                status = ReconciliationStatus.DISCREPANCY;
                discrepancy = ourAmount.subtract(providerAmount);
                notes = String.format("Amount mismatch: Our amount=%s, Provider amount=%s", 
                                     ourAmount, providerAmount);
            } else {
                status = ReconciliationStatus.DISCREPANCY;
                notes = String.format("Status mismatch: Our status=%s, Provider status=%s", 
                                     payment.getStatus(), providerPayment.getStatus());
            }

            createReconciliationRecord(
                payment.getProvider(),
                payment.getProviderPaymentId(),
                payment,
                status,
                ourAmount,
                providerAmount,
                notes
            );

            log.info("Reconciled payment {}: status={}, discrepancy={}", 
                     payment.getId(), status, discrepancy);

        } catch (Exception e) {
            log.error("Failed to fetch payment from provider: {}", e.getMessage());
            throw e;
        }
    }

    /**
     * Create a reconciliation record
     */
    private void createReconciliationRecord(
            PaymentProvider provider,
            String providerTransactionId,
            Payment payment,
            ReconciliationStatus status,
            BigDecimal ourAmount,
            BigDecimal providerAmount,
            String notes) {

        BigDecimal discrepancy = null;
        if (ourAmount != null && providerAmount != null) {
            discrepancy = ourAmount.subtract(providerAmount);
        }

        ReconciliationRecord record = ReconciliationRecord.builder()
            .provider(provider)
            .providerTransactionId(providerTransactionId)
            .payment(payment)
            .status(status)
            .ourAmount(ourAmount)
            .providerAmount(providerAmount)
            .discrepancyAmount(discrepancy)
            .notes(notes)
            .reconciliationDate(LocalDateTime.now())
            .build();

        reconciliationRepository.save(record);
    }

    /**
     * Get reconciliation report for a date range
     */
    public List<ReconciliationRecord> getReconciliationReport(
            PaymentProvider provider, 
            LocalDateTime start, 
            LocalDateTime end) {
        return reconciliationRepository
            .findByProviderAndReconciliationDateBetween(provider, start, end);
    }

    /**
     * Get all unmatched reconciliation records
     */
    public List<ReconciliationRecord> getUnmatchedRecords() {
        return reconciliationRepository.findByStatus(ReconciliationStatus.UNMATCHED);
    }

    /**
     * Get all discrepancy records
     */
    public List<ReconciliationRecord> getDiscrepancies() {
        return reconciliationRepository.findByStatus(ReconciliationStatus.DISCREPANCY);
    }

    /**
     * Check if reconciliation is enabled
     */
    private boolean isReconciliationEnabled() {
        // This would read from configuration
        return true;
    }
}
