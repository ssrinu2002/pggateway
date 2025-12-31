# Payment Gateway Abstraction

A production-grade Spring Boot application that provides a unified abstraction layer over multiple payment providers (Stripe, PayPal, Square). Built with Java 17 and designed to demonstrate enterprise-level software engineering patterns.

## 🏗️ Architecture Overview

This application implements a **Payment Gateway Abstraction Layer** that allows seamless integration with multiple payment providers while maintaining a consistent API interface.

### High-Level Architecture

```
┌─────────────────────────────────────────────────────────────────┐
│                        REST API Layer                            │
│  ┌──────────────┐  ┌──────────────┐  ┌──────────────┐         │
│  │   Payment    │  │   Webhook    │  │Reconciliation│         │
│  │  Controller  │  │  Controller  │  │  Controller  │         │
│  └──────────────┘  └──────────────┘  └──────────────┘         │
└────────────────────────────┬────────────────────────────────────┘
                             │
┌────────────────────────────┴────────────────────────────────────┐
│                      Service Layer                               │
│  ┌──────────────┐  ┌──────────────┐  ┌──────────────┐         │
│  │   Payment    │  │   Webhook    │  │Reconciliation│         │
│  │   Service    │  │   Service    │  │   Service    │         │
│  └──────┬───────┘  └──────────────┘  └──────────────┘         │
│         │                                                        │
│  ┌──────┴───────┐                                               │
│  │ Idempotency  │                                               │
│  │   Service    │                                               │
│  └──────────────┘                                               │
└────────────────────────────┬────────────────────────────────────┘
                             │
┌────────────────────────────┴────────────────────────────────────┐
│              Payment Gateway Abstraction Layer                   │
│                 (Strategy Pattern)                               │
│  ┌──────────────────────────────────────────────────┐          │
│  │         PaymentGateway Interface                  │          │
│  └─────────┬──────────────┬──────────────┬──────────┘          │
│            │              │              │                      │
│  ┌─────────▼──┐  ┌────────▼───┐  ┌──────▼─────┐              │
│  │   Stripe   │  │   PayPal   │  │   Square   │              │
│  │  Adapter   │  │  Adapter   │  │  Adapter   │              │
│  └─────────┬──┘  └────────┬───┘  └──────┬─────┘              │
└────────────┼──────────────┼──────────────┼────────────────────┘
             │              │              │
             ▼              ▼              ▼
    ┌────────────┐  ┌────────────┐  ┌────────────┐
    │   Stripe   │  │   PayPal   │  │   Square   │
    │    API     │  │    API     │  │    API     │
    └────────────┘  └────────────┘  └────────────┘
```

## 🎯 Key Features

### 1. **Multi-Provider Support**
- **Stripe**: Full integration with Stripe Payment Intents API
- **PayPal**: PayPal Checkout SDK integration
- **Square**: Mock implementation (ready for real SDK integration)

### 2. **Retry Logic**
- Automatic retry with exponential backoff
- Configurable retry attempts and intervals
- Recovery mechanisms for failed transactions

### 3. **Idempotency Keys**
- Prevents duplicate payment processing
- Request hashing for conflict detection
- Automatic cleanup of expired keys

### 4. **Webhook Validation**
- Signature verification for all providers
- Duplicate event detection
- Asynchronous webhook processing

### 5. **Reconciliation Patterns**
- Daily automated reconciliation
- Discrepancy detection
- Manual reconciliation triggers
- Comprehensive reporting

## 📐 Design Patterns Used

### Strategy Pattern
The `PaymentGateway` interface defines a common contract for all payment providers, allowing runtime selection of payment processors.

```java
public interface PaymentGateway {
    PaymentResponse processPayment(PaymentRequest request);
    PaymentResponse capturePayment(Payment payment);
    PaymentResponse refundPayment(RefundRequest request);
    // ... more methods
}
```

### Factory Pattern
The `PaymentGatewayFactory` manages gateway instances and provides the appropriate implementation based on provider selection.

```java
public PaymentGateway getGateway(PaymentProvider provider) {
    PaymentGateway gateway = gateways.get(provider);
    if (!gateway.isAvailable()) {
        throw new PaymentException("Provider not available");
    }
    return gateway;
}
```

### Adapter Pattern
Each payment provider adapter (`StripePaymentGateway`, `PayPalPaymentGateway`, `SquarePaymentGateway`) adapts the provider's specific API to our common interface.

### Repository Pattern
JPA repositories provide data access abstraction with custom query methods.

## 🔄 Payment Flow Sequence Diagram

```
┌──────┐          ┌────────────┐       ┌─────────────┐      ┌──────────┐      ┌──────────┐
│Client│          │   Payment  │       │ Idempotency │      │ Gateway  │      │ Provider │
│      │          │  Service   │       │   Service   │      │ Factory  │      │   API    │
└──┬───┘          └─────┬──────┘       └──────┬──────┘      └────┬─────┘      └────┬─────┘
   │                    │                     │                   │                 │
   │  POST /payments    │                     │                   │                 │
   │───────────────────>│                     │                   │                 │
   │                    │                     │                   │                 │
   │                    │  checkIdempotency() │                   │                 │
   │                    │────────────────────>│                   │                 │
   │                    │                     │                   │                 │
   │                    │  <cached response>  │                   │                 │
   │                    │<────────────────────│                   │                 │
   │                    │                     │                   │                 │
   │                    │  getGateway(STRIPE) │                   │                 │
   │                    │────────────────────────────────────────>│                 │
   │                    │                     │                   │                 │
   │                    │                     │            return │                 │
   │                    │<────────────────────────────────────────│                 │
   │                    │                     │                   │                 │
   │                    │  processPayment()   │                   │                 │
   │                    │─────────────────────────────────────────────────────────>│
   │                    │                     │                   │                 │
   │                    │                     │                   │  PaymentIntent  │
   │                    │<─────────────────────────────────────────────────────────│
   │                    │                     │                   │                 │
   │                    │  storeResult()      │                   │                 │
   │                    │────────────────────>│                   │                 │
   │                    │                     │                   │                 │
   │  PaymentResponse   │                     │                   │                 │
   │<───────────────────│                     │                   │                 │
   │                    │                     │                   │                 │
```

## 🚀 Getting Started

### Prerequisites

- Java 17 or higher
- Maven 3.6+
- (Optional) Docker for containerized deployment

### Installation

1. **Clone the repository**
```bash
git clone <repository-url>
cd payment-gateway-abstraction
```

2. **Configure environment variables**

Create a `.env` file or set environment variables:

```bash
# Stripe
export STRIPE_API_KEY=sk_test_your_stripe_key
export STRIPE_WEBHOOK_SECRET=whsec_your_webhook_secret

# PayPal
export PAYPAL_CLIENT_ID=your_paypal_client_id
export PAYPAL_CLIENT_SECRET=your_paypal_secret
export PAYPAL_WEBHOOK_ID=your_webhook_id

# Square
export SQUARE_ACCESS_TOKEN=your_square_token
export SQUARE_WEBHOOK_SECRET=your_webhook_secret
```

3. **Build the project**
```bash
mvn clean install
```

4. **Run the application**
```bash
mvn spring-boot:run
```

The application will start on `http://localhost:8080`

### Database Access

H2 Console is available at: `http://localhost:8080/h2-console`
- JDBC URL: `jdbc:h2:mem:paymentdb`
- Username: `sa`
- Password: (leave empty)

## 📡 API Endpoints

### Payment Operations

#### Create Payment
```http
POST /api/v1/payments
Content-Type: application/json

{
  "idempotencyKey": "unique-key-123",
  "provider": "STRIPE",
  "amount": 100.00,
  "currency": "USD",
  "customerEmail": "customer@example.com",
  "description": "Product purchase",
  "captureImmediately": true
}
```

#### Get Payment
```http
GET /api/v1/payments/{id}
```

#### Capture Payment
```http
POST /api/v1/payments/{id}/capture
```

#### Refund Payment
```http
POST /api/v1/payments/refund
Content-Type: application/json

{
  "paymentId": "payment-id",
  "amount": 50.00,
  "reason": "Customer request",
  "idempotencyKey": "refund-key-456"
}
```

### Webhook Endpoints

#### Stripe Webhook
```http
POST /api/v1/webhooks/stripe
Stripe-Signature: signature-value
Content-Type: application/json

{webhook payload}
```

#### PayPal Webhook
```http
POST /api/v1/webhooks/paypal
PAYPAL-TRANSMISSION-SIG: signature-value
Content-Type: application/json

{webhook payload}
```

#### Square Webhook
```http
POST /api/v1/webhooks/square
X-Square-Signature: signature-value
Content-Type: application/json

{webhook payload}
```

### Reconciliation Operations

#### Run Manual Reconciliation
```http
POST /api/v1/reconciliation/run?provider=STRIPE&start=2024-01-01T00:00:00&end=2024-01-31T23:59:59
```

#### Get Reconciliation Report
```http
GET /api/v1/reconciliation/report?provider=STRIPE&start=2024-01-01T00:00:00&end=2024-01-31T23:59:59
```

#### Get Discrepancies
```http
GET /api/v1/reconciliation/discrepancies
```

## 🔧 Configuration

### Application Properties

Key configuration in `application.yml`:

```yaml
payment:
  providers:
    stripe:
      enabled: true
    paypal:
      enabled: true
    square:
      enabled: true
  
  retry:
    max-attempts: 3
    initial-interval: 1000
    multiplier: 2.0
  
  idempotency:
    key-ttl-hours: 24
  
  reconciliation:
    enabled: true
    cron: "0 0 2 * * ?"  # Daily at 2 AM
    lookback-days: 7
```

## 🛡️ Error Handling

The application implements production-grade error handling with:

- **Global Exception Handler**: Centralized error handling with `@ControllerAdvice`
- **Custom Exception Types**: Domain-specific exceptions
- **Standardized Error Responses**: Consistent error format
- **Comprehensive Logging**: Detailed error logging for debugging

### Error Response Format

```json
{
  "timestamp": "2024-01-15T10:30:00",
  "status": 400,
  "error": "Payment Error",
  "message": "Payment processing failed",
  "errorCode": "PAYMENT_ERROR",
  "path": "/api/v1/payments"
}
```

## 📊 Monitoring & Observability

### Actuator Endpoints

- Health: `http://localhost:8080/actuator/health`
- Metrics: `http://localhost:8080/actuator/metrics`
- Prometheus: `http://localhost:8080/actuator/prometheus`

### Logging

Structured logging with different levels:
- `DEBUG`: Detailed flow information
- `INFO`: Important business events
- `WARN`: Recoverable issues
- `ERROR`: Critical failures

## 🧪 Testing

Run tests with:
```bash
mvn test
```

## 🔒 Security Considerations

1. **API Keys**: Never commit API keys to version control
2. **Webhook Signatures**: Always validate webhook signatures
3. **Idempotency**: Prevents replay attacks
4. **HTTPS**: Use HTTPS in production
5. **Rate Limiting**: Implement rate limiting for APIs
6. **Input Validation**: Comprehensive request validation

## 📈 Performance Optimization

- **Async Processing**: Webhook processing is asynchronous
- **Connection Pooling**: Database connection pooling
- **Caching**: Idempotency key caching
- **Batch Operations**: Reconciliation processes in batches

## 🚢 Deployment

### Docker Deployment

```dockerfile
FROM openjdk:17-jdk-slim
COPY target/payment-gateway-abstraction-1.0.0.jar app.jar
ENTRYPOINT ["java", "-jar", "/app.jar"]
```

Build and run:
```bash
docker build -t payment-gateway .
docker run -p 8080:8080 payment-gateway
```

## 📝 License

This project is for educational and demonstration purposes.

## 🤝 Contributing

Contributions are welcome! Please follow these steps:
1. Fork the repository
2. Create a feature branch
3. Commit your changes
4. Push to the branch
5. Open a Pull Request

## 📞 Support

For questions or issues, please open an issue on the repository.

---

**Built with ❤️ using Spring Boot and Java 17**
