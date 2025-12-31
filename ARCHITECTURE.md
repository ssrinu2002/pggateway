# Architecture Deep Dive

## Design Patterns Implementation

### 1. Strategy Pattern

**Problem**: Need to support multiple payment providers with different APIs while maintaining a consistent interface.

**Solution**: Define a common `PaymentGateway` interface that all providers implement.

```java
// Strategy Interface
public interface PaymentGateway {
    PaymentResponse processPayment(PaymentRequest request);
    PaymentResponse capturePayment(Payment payment);
    PaymentResponse refundPayment(RefundRequest request);
    PaymentResponse getPaymentStatus(String providerPaymentId);
    boolean validateWebhookSignature(String payload, String signature);
    boolean isAvailable();
}

// Concrete Strategies
@Component
public class StripePaymentGateway implements PaymentGateway { ... }

@Component
public class PayPalPaymentGateway implements PaymentGateway { ... }

@Component
public class SquarePaymentGateway implements PaymentGateway { ... }
```

**Benefits**:
- Easy to add new payment providers
- Providers can be swapped at runtime
- Each provider's implementation is isolated
- Testable through interface mocking

### 2. Factory Pattern

**Problem**: Need a centralized way to create and manage payment gateway instances.

**Solution**: `PaymentGatewayFactory` that maintains a registry of all available gateways.

```java
@Component
public class PaymentGatewayFactory {
    private final Map<PaymentProvider, PaymentGateway> gateways;
    
    public PaymentGateway getGateway(PaymentProvider provider) {
        PaymentGateway gateway = gateways.get(provider);
        if (!gateway.isAvailable()) {
            throw new PaymentException("Provider not available");
        }
        return gateway;
    }
}
```

**Benefits**:
- Single point of gateway creation
- Runtime availability checking
- Dependency injection friendly
- Easy to extend

### 3. Adapter Pattern

**Problem**: Each payment provider has a unique API structure that doesn't match our domain model.

**Solution**: Each gateway adapter translates between provider-specific APIs and our common interface.

```java
// Our domain model
PaymentRequest -> PaymentGateway -> PaymentResponse

// Stripe adapter translates to:
PaymentRequest -> Stripe PaymentIntent API -> PaymentResponse

// PayPal adapter translates to:
PaymentRequest -> PayPal Orders API -> PaymentResponse
```

**Benefits**:
- Isolates provider-specific code
- Easier to maintain provider integrations
- Domain model stays clean
- Provider changes don't affect business logic

### 4. Repository Pattern

**Problem**: Need to abstract data access logic from business logic.

**Solution**: Spring Data JPA repositories provide clean data access.

```java
@Repository
public interface PaymentRepository extends JpaRepository<Payment, Long> {
    Optional<Payment> findByIdempotencyKey(String idempotencyKey);
    Optional<Payment> findByProviderAndProviderPaymentId(
        PaymentProvider provider, 
        String providerPaymentId
    );
}
```

**Benefits**:
- Business logic doesn't depend on persistence details
- Easy to test with mocks
- Database can be changed without affecting services
- Query methods are self-documenting

## Retry Logic Implementation

### Spring Retry Configuration

```java
@Configuration
@EnableRetry
public class RetryConfig {
    @Bean
    public RetryTemplate retryTemplate() {
        RetryTemplate template = new RetryTemplate();
        
        // Retry up to 3 times
        SimpleRetryPolicy retryPolicy = new SimpleRetryPolicy();
        retryPolicy.setMaxAttempts(3);
        
        // Exponential backoff: 1s, 2s, 4s
        ExponentialBackOffPolicy backOffPolicy = new ExponentialBackOffPolicy();
        backOffPolicy.setInitialInterval(1000);
        backOffPolicy.setMultiplier(2.0);
        backOffPolicy.setMaxInterval(10000);
        
        template.setRetryPolicy(retryPolicy);
        template.setBackOffPolicy(backOffPolicy);
        
        return template;
    }
}
```

### Declarative Retry with Annotations

```java
@Service
public class PaymentService {
    
    @Retryable(
        retryFor = {PaymentException.class},
        maxAttempts = 3,
        backoff = @Backoff(delay = 1000, multiplier = 2.0)
    )
    public PaymentResponse processPayment(PaymentRequest request) {
        // Processing logic with automatic retry
    }
    
    @Recover
    public PaymentResponse recover(PaymentException e, PaymentRequest request) {
        // Called after all retries are exhausted
        return PaymentResponse.builder()
            .status(PaymentStatus.FAILED)
            .errorCode("MAX_RETRIES_EXCEEDED")
            .build();
    }
}
```

## Idempotency Implementation

### How It Works

1. **Request Arrives**: Client sends payment request with idempotency key
2. **Hash Check**: System hashes the request body
3. **Key Lookup**: Check if key exists in database
4. **Comparison**:
   - If key exists with same hash → Return cached response
   - If key exists with different hash → Return conflict error
   - If key doesn't exist → Process request and store result

### Implementation

```java
@Service
public class IdempotencyService {
    
    public Optional<IdempotencyKey> checkIdempotency(
            String key, 
            Object requestData) {
        
        String requestHash = hashRequest(requestData);
        Optional<IdempotencyKey> existing = repository.findByIdempotencyKey(key);
        
        if (existing.isPresent()) {
            if (!existing.get().getRequestHash().equals(requestHash)) {
                throw new IdempotencyException("Key conflict");
            }
            return existing; // Return cached response
        }
        
        return Optional.empty();
    }
    
    private String hashRequest(Object requestData) {
        String json = gson.toJson(requestData);
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        byte[] hash = digest.digest(json.getBytes(StandardCharsets.UTF_8));
        return Base64.getEncoder().encodeToString(hash);
    }
}
```

### Benefits

- Prevents duplicate charges
- Safe to retry failed requests
- Handles network issues gracefully
- Compliant with payment provider best practices

## Webhook Validation

### Security Flow

```
1. Webhook arrives at endpoint
2. Extract signature from header
3. Compute expected signature using secret
4. Compare signatures
5. If valid → Process event
6. If invalid → Reject with 401
```

### Provider-Specific Validation

#### Stripe
```java
public boolean validateWebhookSignature(String payload, String signature) {
    try {
        Webhook.constructEvent(payload, signature, webhookSecret);
        return true;
    } catch (SignatureVerificationException e) {
        return false;
    }
}
```

#### Square
```java
public boolean validateWebhookSignature(String payload, String signature) {
    Mac mac = Mac.getInstance("HmacSHA256");
    SecretKeySpec secret = new SecretKeySpec(
        webhookSecret.getBytes(), 
        "HmacSHA256"
    );
    mac.init(secret);
    
    byte[] hash = mac.doFinal(payload.getBytes());
    String calculated = Base64.getEncoder().encodeToString(hash);
    
    return calculated.equals(signature);
}
```

### Duplicate Event Prevention

```java
public WebhookEvent processWebhook(
        PaymentProvider provider, 
        String payload, 
        String signature) {
    
    // Validate signature first
    if (!validateSignature(payload, signature)) {
        throw new WebhookValidationException("Invalid signature");
    }
    
    String eventId = extractEventId(payload);
    
    // Check for duplicate
    Optional<WebhookEvent> existing = repository
        .findByProviderAndProviderEventId(provider, eventId);
    
    if (existing.isPresent()) {
        return existing.get(); // Already processed
    }
    
    // Store and process
    return storeAndProcess(provider, payload, eventId);
}
```

## Reconciliation Process

### Daily Reconciliation Flow

```
1. Scheduled Job Triggers (2 AM daily)
2. For Each Provider:
   a. Fetch our payments for date range
   b. For each payment:
      - Query provider API for status
      - Compare amount and status
      - Record match/discrepancy
3. Generate Reconciliation Report
4. Alert on discrepancies
```

### Implementation

```java
@Scheduled(cron = "0 0 2 * * ?")
public void runDailyReconciliation() {
    LocalDateTime start = LocalDate.now().minusDays(1).atStartOfDay();
    LocalDateTime end = start.plusDays(1);
    
    for (PaymentProvider provider : PaymentProvider.values()) {
        reconcileProvider(provider, start, end);
    }
}

private void reconcilePayment(Payment payment, PaymentGateway gateway) {
    PaymentResponse providerData = gateway.getPaymentStatus(
        payment.getProviderPaymentId()
    );
    
    ReconciliationStatus status;
    if (payment.getAmount().equals(providerData.getAmount()) 
        && payment.getStatus() == providerData.getStatus()) {
        status = ReconciliationStatus.MATCHED;
    } else {
        status = ReconciliationStatus.DISCREPANCY;
        alertDiscrepancy(payment, providerData);
    }
    
    createReconciliationRecord(payment, providerData, status);
}
```

## Error Handling Strategy

### Exception Hierarchy

```
RuntimeException
└── PaymentException (base)
    ├── IdempotencyException
    ├── ProviderException
    └── WebhookValidationException
```

### Global Exception Handler

```java
@ControllerAdvice
public class GlobalExceptionHandler {
    
    @ExceptionHandler(PaymentException.class)
    public ResponseEntity<ErrorResponse> handlePaymentException(
            PaymentException ex) {
        
        ErrorResponse error = ErrorResponse.builder()
            .timestamp(LocalDateTime.now())
            .status(400)
            .error("Payment Error")
            .message(ex.getMessage())
            .errorCode(ex.getErrorCode())
            .build();
        
        return ResponseEntity.badRequest().body(error);
    }
}
```

### Error Response Format

All errors follow a consistent format:

```json
{
  "timestamp": "2024-01-15T10:30:00",
  "status": 400,
  "error": "Payment Error",
  "message": "Detailed error message",
  "errorCode": "PAYMENT_ERROR",
  "path": "/api/v1/payments"
}
```

## Database Schema

### Entity Relationships

```
Payment (1) ──< (N) Transaction
Payment (1) ──< (N) ReconciliationRecord
Payment (1) ─── (1) IdempotencyKey
```

### Indexes

Critical indexes for performance:

- `payments.idempotency_key` (unique)
- `payments.provider_payment_id` (unique per provider)
- `idempotency_keys.expires_at` (for cleanup job)
- `webhook_events.provider_event_id` (unique per provider)

## Performance Considerations

### Async Processing

```java
@Async
public void processWebhookAsync(WebhookEvent event) {
    // Long-running webhook processing
    // Doesn't block webhook endpoint response
}
```

### Connection Pooling

Spring Boot automatically configures HikariCP:

```yaml
spring:
  datasource:
    hikari:
      maximum-pool-size: 10
      minimum-idle: 5
      connection-timeout: 30000
```

### Caching Strategy

- Idempotency keys cached for TTL period
- Payment gateway availability status cached
- Configuration properties cached at startup

## Monitoring & Observability

### Metrics Tracked

- Payment success/failure rates
- Average payment processing time
- Retry attempt counts
- Webhook processing latency
- Reconciliation discrepancy counts

### Logging Strategy

- **INFO**: Business events (payment created, captured, refunded)
- **WARN**: Recoverable issues (retry attempt, webhook validation failure)
- **ERROR**: Critical failures (payment failed, reconciliation discrepancy)
- **DEBUG**: Detailed flow for troubleshooting

### Health Checks

```java
@Component
public class PaymentGatewayHealthIndicator implements HealthIndicator {
    
    @Override
    public Health health() {
        boolean allHealthy = checkAllProviders();
        
        if (allHealthy) {
            return Health.up()
                .withDetail("providers", "All providers operational")
                .build();
        } else {
            return Health.down()
                .withDetail("providers", "Some providers unavailable")
                .build();
        }
    }
}
```

## Security Best Practices

1. **Never log sensitive data**: Payment details, API keys, signatures
2. **Validate all inputs**: Use Bean Validation annotations
3. **Verify webhook signatures**: Always validate before processing
4. **Use HTTPS**: All production endpoints must use TLS
5. **Rate limiting**: Implement rate limiting on public endpoints
6. **API key rotation**: Support key rotation without downtime
7. **Audit logging**: Log all payment operations for compliance

## Testing Strategy

### Unit Tests
- Service layer logic
- Gateway adapters
- Idempotency service
- Reconciliation logic

### Integration Tests
- Controller endpoints
- Database operations
- Provider SDK integration

### Contract Tests
- Verify provider API compatibility
- Webhook payload validation

### Load Tests
- Payment processing throughput
- Concurrent request handling
- Database performance under load
