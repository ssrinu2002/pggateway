package com.paymentgateway.repository;

import com.paymentgateway.domain.entity.WebhookEvent;
import com.paymentgateway.domain.enums.PaymentProvider;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface WebhookEventRepository extends JpaRepository<WebhookEvent, Long> {
    
    Optional<WebhookEvent> findByProviderAndProviderEventId(PaymentProvider provider, String providerEventId);
    
    List<WebhookEvent> findByProcessedFalse();
    
    List<WebhookEvent> findByProvider(PaymentProvider provider);
}
