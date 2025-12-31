package com.paymentgateway.gateway;

import com.paymentgateway.domain.enums.PaymentProvider;
import com.paymentgateway.exception.PaymentException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Factory Pattern: Creates and manages payment gateway instances
 * This factory uses dependency injection to maintain a registry of all available gateways
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class PaymentGatewayFactory {

    private final Map<PaymentProvider, PaymentGateway> gateways;

    public PaymentGatewayFactory(List<PaymentGateway> gatewayList) {
        this.gateways = gatewayList.stream()
            .collect(Collectors.toMap(
                this::getProviderForGateway,
                Function.identity()
            ));
        log.info("Initialized PaymentGatewayFactory with {} providers", gateways.size());
    }

    /**
     * Get a payment gateway for a specific provider
     * @param provider The payment provider
     * @return The payment gateway implementation
     * @throws PaymentException if provider is not supported
     */
    public PaymentGateway getGateway(PaymentProvider provider) {
        PaymentGateway gateway = gateways.get(provider);
        if (gateway == null) {
            throw new PaymentException("Unsupported payment provider: " + provider);
        }
        if (!gateway.isAvailable()) {
            throw new PaymentException("Payment provider " + provider + " is not available");
        }
        return gateway;
    }

    /**
     * Extract provider type from gateway instance
     */
    private PaymentProvider getProviderForGateway(PaymentGateway gateway) {
        String className = gateway.getClass().getSimpleName();
        if (className.contains("Stripe")) {
            return PaymentProvider.STRIPE;
        } else if (className.contains("PayPal")) {
            return PaymentProvider.PAYPAL;
        } else if (className.contains("Square")) {
            return PaymentProvider.SQUARE;
        }
        throw new IllegalStateException("Unknown gateway type: " + className);
    }
}
