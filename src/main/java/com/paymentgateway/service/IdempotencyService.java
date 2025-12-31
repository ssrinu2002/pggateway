package com.paymentgateway.service;

import com.google.gson.Gson;
import com.paymentgateway.config.PaymentProviderProperties;
import com.paymentgateway.domain.entity.IdempotencyKey;
import com.paymentgateway.exception.IdempotencyException;
import com.paymentgateway.repository.IdempotencyKeyRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.Optional;

/**
 * Service for managing idempotency keys to prevent duplicate payment processing
 * Implements idempotency pattern for safe payment retries
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class IdempotencyService {

    private final IdempotencyKeyRepository repository;
    private final PaymentProviderProperties properties;
    private final Gson gson;

    /**
     * Check if a request with this idempotency key has been processed before
     * @param key The idempotency key
     * @param requestData The request data to hash and compare
     * @return Optional containing the previous response if exists
     */
    @Transactional
    public Optional<IdempotencyKey> checkIdempotency(String key, Object requestData) {
        String requestHash = hashRequest(requestData);
        
        Optional<IdempotencyKey> existing = repository.findByIdempotencyKey(key);
        
        if (existing.isPresent()) {
            IdempotencyKey record = existing.get();
            
            // Check if the key has expired
            if (record.getExpiresAt().isBefore(LocalDateTime.now())) {
                log.info("Idempotency key {} has expired, removing", key);
                repository.delete(record);
                return Optional.empty();
            }
            
            // Verify request hash matches
            if (!record.getRequestHash().equals(requestHash)) {
                throw new IdempotencyException(
                    "Idempotency key conflict: same key used for different request");
            }
            
            log.info("Request with idempotency key {} already processed", key);
            return Optional.of(record);
        }
        
        return Optional.empty();
    }

    /**
     * Store the result of a processed request
     * @param key The idempotency key
     * @param requestData The request data
     * @param responseData The response data
     * @param httpStatus The HTTP status code
     */
    @Transactional
    public void storeResult(String key, Object requestData, Object responseData, int httpStatus) {
        String requestHash = hashRequest(requestData);
        String responseJson = gson.toJson(responseData);
        
        LocalDateTime expiresAt = LocalDateTime.now()
            .plusHours(properties.getIdempotency().getKeyTtlHours());
        
        IdempotencyKey record = IdempotencyKey.builder()
            .idempotencyKey(key)
            .requestHash(requestHash)
            .responseData(responseJson)
            .httpStatus(httpStatus)
            .expiresAt(expiresAt)
            .build();
        
        repository.save(record);
        log.debug("Stored idempotency key {} with expiry {}", key, expiresAt);
    }

    /**
     * Clean up expired idempotency keys
     * Runs daily at 3 AM
     */
    @Scheduled(cron = "0 0 3 * * ?")
    @Transactional
    public void cleanupExpiredKeys() {
        LocalDateTime now = LocalDateTime.now();
        repository.deleteByExpiresAtBefore(now);
        log.info("Cleaned up expired idempotency keys before {}", now);
    }

    /**
     * Hash the request data for comparison
     */
    private String hashRequest(Object requestData) {
        try {
            String json = gson.toJson(requestData);
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(json.getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(hash);
        } catch (Exception e) {
            throw new IdempotencyException("Failed to hash request data", e);
        }
    }
}
