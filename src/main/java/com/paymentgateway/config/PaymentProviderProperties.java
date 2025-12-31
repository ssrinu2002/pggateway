package com.paymentgateway.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

import java.util.Map;

@Data
@Configuration
@ConfigurationProperties(prefix = "payment")
public class PaymentProviderProperties {

    private Map<String, ProviderConfig> providers;
    private RetryConfig retry;
    private IdempotencyConfig idempotency;
    private ReconciliationConfig reconciliation;

    @Data
    public static class ProviderConfig {
        private String apiKey;
        private String clientId;
        private String clientSecret;
        private String accessToken;
        private String webhookSecret;
        private String webhookId;
        private String webhookSignatureKey;
        private String mode;
        private String environment;
        private boolean enabled;
    }

    @Data
    public static class RetryConfig {
        private int maxAttempts;
        private long initialInterval;
        private double multiplier;
        private long maxInterval;
    }

    @Data
    public static class IdempotencyConfig {
        private int keyTtlHours;
    }

    @Data
    public static class ReconciliationConfig {
        private boolean enabled;
        private String cron;
        private int lookbackDays;
    }
}
