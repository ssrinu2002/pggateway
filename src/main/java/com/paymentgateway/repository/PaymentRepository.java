package com.paymentgateway.repository;

import com.paymentgateway.domain.entity.Payment;
import com.paymentgateway.domain.enums.PaymentProvider;
import com.paymentgateway.domain.enums.PaymentStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface PaymentRepository extends JpaRepository<Payment, Long> {
    
    Optional<Payment> findByIdempotencyKey(String idempotencyKey);
    
    Optional<Payment> findByProviderAndProviderPaymentId(PaymentProvider provider, String providerPaymentId);
    
    List<Payment> findByStatus(PaymentStatus status);
    
    List<Payment> findByProviderAndCreatedAtBetween(
        PaymentProvider provider, 
        LocalDateTime start, 
        LocalDateTime end
    );
    
    List<Payment> findByCreatedAtBetween(LocalDateTime start, LocalDateTime end);
}
