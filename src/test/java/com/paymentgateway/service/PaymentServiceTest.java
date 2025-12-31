package com.paymentgateway.service;

import com.paymentgateway.domain.dto.PaymentRequest;
import com.paymentgateway.domain.dto.PaymentResponse;
import com.paymentgateway.domain.entity.Payment;
import com.paymentgateway.domain.enums.PaymentProvider;
import com.paymentgateway.domain.enums.PaymentStatus;
import com.paymentgateway.gateway.PaymentGateway;
import com.paymentgateway.gateway.PaymentGatewayFactory;
import com.paymentgateway.repository.PaymentRepository;
import com.paymentgateway.repository.TransactionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PaymentServiceTest {

    @Mock
    private PaymentRepository paymentRepository;

    @Mock
    private TransactionRepository transactionRepository;

    @Mock
    private PaymentGatewayFactory gatewayFactory;

    @Mock
    private IdempotencyService idempotencyService;

    @Mock
    private PaymentGateway paymentGateway;

    @InjectMocks
    private PaymentService paymentService;

    private PaymentRequest paymentRequest;
    private Payment payment;
    private PaymentResponse paymentResponse;

    @BeforeEach
    void setUp() {
        paymentRequest = PaymentRequest.builder()
            .idempotencyKey("test-key-123")
            .provider(PaymentProvider.STRIPE)
            .amount(new BigDecimal("100.00"))
            .currency("USD")
            .customerEmail("test@example.com")
            .description("Test payment")
            .captureImmediately(true)
            .build();

        payment = Payment.builder()
            .id(1L)
            .idempotencyKey("test-key-123")
            .provider(PaymentProvider.STRIPE)
            .providerPaymentId("pi_test123")
            .amount(new BigDecimal("100.00"))
            .currency("USD")
            .status(PaymentStatus.COMPLETED)
            .customerEmail("test@example.com")
            .description("Test payment")
            .retryCount(0)
            .build();

        paymentResponse = PaymentResponse.builder()
            .id(1L)
            .idempotencyKey("test-key-123")
            .provider(PaymentProvider.STRIPE)
            .providerPaymentId("pi_test123")
            .amount(new BigDecimal("100.00"))
            .currency("USD")
            .status(PaymentStatus.COMPLETED)
            .customerEmail("test@example.com")
            .description("Test payment")
            .build();
    }

    @Test
    void testProcessPayment_Success() {
        // Arrange
        when(idempotencyService.checkIdempotency(anyString(), any())).thenReturn(Optional.empty());
        when(paymentRepository.findByIdempotencyKey(anyString())).thenReturn(Optional.empty());
        when(paymentRepository.save(any(Payment.class))).thenReturn(payment);
        when(gatewayFactory.getGateway(any(PaymentProvider.class))).thenReturn(paymentGateway);
        when(paymentGateway.processPayment(any(PaymentRequest.class))).thenReturn(paymentResponse);

        // Act
        PaymentResponse result = paymentService.processPayment(paymentRequest);

        // Assert
        assertNotNull(result);
        assertEquals(PaymentStatus.COMPLETED, result.getStatus());
        assertEquals("pi_test123", result.getProviderPaymentId());
        
        verify(paymentRepository, times(2)).save(any(Payment.class));
        verify(idempotencyService).storeResult(anyString(), any(), any(), anyInt());
    }

    @Test
    void testGetPayment_Success() {
        // Arrange
        when(paymentRepository.findById(1L)).thenReturn(Optional.of(payment));

        // Act
        PaymentResponse result = paymentService.getPayment(1L);

        // Assert
        assertNotNull(result);
        assertEquals(1L, result.getId());
        assertEquals("test-key-123", result.getIdempotencyKey());
        
        verify(paymentRepository).findById(1L);
    }
}
