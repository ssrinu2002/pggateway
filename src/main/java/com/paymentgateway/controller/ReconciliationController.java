package com.paymentgateway.controller;

import com.paymentgateway.domain.entity.ReconciliationRecord;
import com.paymentgateway.domain.enums.PaymentProvider;
import com.paymentgateway.service.ReconciliationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;

/**
 * REST API Controller for reconciliation operations
 */
@Slf4j
@RestController
@RequestMapping("/api/v1/reconciliation")
@RequiredArgsConstructor
public class ReconciliationController {

    private final ReconciliationService reconciliationService;

    /**
     * Trigger manual reconciliation for a provider
     * POST /api/v1/reconciliation/run
     */
    @PostMapping("/run")
    public ResponseEntity<String> runReconciliation(
            @RequestParam PaymentProvider provider,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime start,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime end) {
        
        log.info("Manual reconciliation requested for {} from {} to {}", provider, start, end);
        
        reconciliationService.reconcileProvider(provider, start, end);
        
        return ResponseEntity.ok("Reconciliation initiated");
    }

    /**
     * Get reconciliation report
     * GET /api/v1/reconciliation/report
     */
    @GetMapping("/report")
    public ResponseEntity<List<ReconciliationRecord>> getReport(
            @RequestParam PaymentProvider provider,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime start,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime end) {
        
        log.info("Fetching reconciliation report for {} from {} to {}", provider, start, end);
        
        List<ReconciliationRecord> records = reconciliationService.getReconciliationReport(
            provider, start, end
        );
        
        return ResponseEntity.ok(records);
    }

    /**
     * Get all discrepancies
     * GET /api/v1/reconciliation/discrepancies
     */
    @GetMapping("/discrepancies")
    public ResponseEntity<List<ReconciliationRecord>> getDiscrepancies() {
        log.info("Fetching reconciliation discrepancies");
        
        List<ReconciliationRecord> records = reconciliationService.getDiscrepancies();
        
        return ResponseEntity.ok(records);
    }

    /**
     * Get all unmatched records
     * GET /api/v1/reconciliation/unmatched
     */
    @GetMapping("/unmatched")
    public ResponseEntity<List<ReconciliationRecord>> getUnmatched() {
        log.info("Fetching unmatched reconciliation records");
        
        List<ReconciliationRecord> records = reconciliationService.getUnmatchedRecords();
        
        return ResponseEntity.ok(records);
    }
}
