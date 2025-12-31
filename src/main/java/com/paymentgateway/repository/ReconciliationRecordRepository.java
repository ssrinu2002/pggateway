package com.paymentgateway.repository;

import com.paymentgateway.domain.entity.ReconciliationRecord;
import com.paymentgateway.domain.enums.PaymentProvider;
import com.paymentgateway.domain.enums.ReconciliationStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface ReconciliationRecordRepository extends JpaRepository<ReconciliationRecord, Long> {
    
    List<ReconciliationRecord> findByStatus(ReconciliationStatus status);
    
    List<ReconciliationRecord> findByProviderAndReconciliationDateBetween(
        PaymentProvider provider,
        LocalDateTime start,
        LocalDateTime end
    );
    
    List<ReconciliationRecord> findByProviderTransactionId(String providerTransactionId);
}
