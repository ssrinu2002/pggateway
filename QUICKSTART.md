# Quick Start Guide

Get the Payment Gateway Abstraction up and running in 5 minutes!

## Prerequisites

Ensure you have installed:
- ☑️ Java 17 or higher
- ☑️ Maven 3.6+
- ☑️ Your favorite IDE (IntelliJ IDEA, Eclipse, VS Code)

## Step 1: Clone and Build

```bash
cd payment-gateway-abstraction
mvn clean install
```

This will:
- Download all dependencies
- Compile the code
- Run tests
- Create the JAR file

## Step 2: Run the Application

```bash
mvn spring-boot:run
```

You should see:
```
  .   ____          _            __ _ _
 /\\ / ___'_ __ _ _(_)_ __  __ _ \ \ \ \
( ( )\___ | '_ | '_| | '_ \/ _` | \ \ \ \
 \\/  ___)| |_)| | | | | || (_| |  ) ) ) )
  '  |____| .__|_| |_|_| |_\__, | / / / /
 =========|_|==============|___/=/_/_/_/
 :: Spring Boot ::                (v3.2.0)

...
Started PaymentGatewayApplication in 3.456 seconds
```

The application will be available at: **http://localhost:8080**

## Step 3: Verify It's Running

Open your browser or use curl:

```bash
curl http://localhost:8080/api/v1/health
```

Expected response:
```json
{
  "status": "UP",
  "timestamp": "2024-01-15T10:30:00",
  "service": "Payment Gateway Abstraction",
  "version": "1.0.0"
}
```

## Step 4: Access H2 Database Console

1. Open: **http://localhost:8080/h2-console**
2. Use these settings:
   - JDBC URL: `jdbc:h2:mem:paymentdb`
   - Username: `sa`
   - Password: (leave empty)
3. Click **Connect**

## Step 5: Make Your First Payment

### Using curl:

```bash
curl -X POST http://localhost:8080/api/v1/payments \
  -H "Content-Type: application/json" \
  -d '{
    "idempotencyKey": "my-first-payment",
    "provider": "STRIPE",
    "amount": 10.00,
    "currency": "USD",
    "customerEmail": "test@example.com",
    "description": "Test payment"
  }'
```

### Using Postman:

1. Create a new POST request
2. URL: `http://localhost:8080/api/v1/payments`
3. Headers: `Content-Type: application/json`
4. Body (raw JSON):
```json
{
  "idempotencyKey": "unique-key-123",
  "provider": "STRIPE",
  "amount": 25.50,
  "currency": "USD",
  "customerEmail": "customer@example.com",
  "description": "Product purchase"
}
```

Expected response:
```json
{
  "id": 1,
  "idempotencyKey": "my-first-payment",
  "provider": "STRIPE",
  "providerPaymentId": "pi_xxxxxxxxxxxxx",
  "amount": 10.00,
  "currency": "USD",
  "status": "COMPLETED",
  "customerEmail": "test@example.com",
  "description": "Test payment",
  "createdAt": "2024-01-15T10:35:00",
  "updatedAt": "2024-01-15T10:35:01"
}
```

## Step 6: View Payment in Database

Go to H2 Console and run:
```sql
SELECT * FROM PAYMENTS;
```

## Common Endpoints

| Endpoint | Method | Description |
|----------|--------|-------------|
| `/api/v1/health` | GET | Health check |
| `/api/v1/payments` | POST | Create payment |
| `/api/v1/payments/{id}` | GET | Get payment details |
| `/api/v1/payments/{id}/capture` | POST | Capture payment |
| `/api/v1/payments/refund` | POST | Refund payment |
| `/h2-console` | GET | Database console |
| `/actuator/health` | GET | Actuator health |

## Configuration (Optional)

To use real payment providers, set environment variables:

### For Stripe:
```bash
export STRIPE_API_KEY=sk_test_your_actual_key
export STRIPE_WEBHOOK_SECRET=whsec_your_secret
```

### For PayPal:
```bash
export PAYPAL_CLIENT_ID=your_client_id
export PAYPAL_CLIENT_SECRET=your_client_secret
```

### For Square:
```bash
export SQUARE_ACCESS_TOKEN=your_access_token
export SQUARE_WEBHOOK_SECRET=your_webhook_secret
```

Then restart the application.

## Testing Features

### Test Idempotency

Send the same request twice:
```bash
# First request
curl -X POST http://localhost:8080/api/v1/payments \
  -H "Content-Type: application/json" \
  -d '{"idempotencyKey": "test-123", "provider": "STRIPE", "amount": 10, "currency": "USD"}'

# Second request (same key) - should return cached response
curl -X POST http://localhost:8080/api/v1/payments \
  -H "Content-Type: application/json" \
  -d '{"idempotencyKey": "test-123", "provider": "STRIPE", "amount": 10, "currency": "USD"}'
```

### Test Validation

Try invalid data:
```bash
curl -X POST http://localhost:8080/api/v1/payments \
  -H "Content-Type: application/json" \
  -d '{"provider": "STRIPE", "amount": -10, "currency": "US"}'
```

You'll get validation errors!

## Troubleshooting

### Port 8080 Already in Use

Change the port in `application.yml`:
```yaml
server:
  port: 8081
```

Or use a command-line argument:
```bash
mvn spring-boot:run -Dspring-boot.run.arguments=--server.port=8081
```

### Dependencies Not Downloading

Clear Maven cache and rebuild:
```bash
rm -rf ~/.m2/repository
mvn clean install
```

### Application Won't Start

Check Java version:
```bash
java -version
```

Should show Java 17 or higher.

## Next Steps

1. ✅ Read the full [README.md](README.md) for complete documentation
2. ✅ Check [API_EXAMPLES.md](API_EXAMPLES.md) for more API usage examples
3. ✅ Review [ARCHITECTURE.md](ARCHITECTURE.md) to understand design patterns
4. ✅ Explore the code in your IDE
5. ✅ Set up webhooks with real providers
6. ✅ Run the test suite: `mvn test`

## Getting Help

- Check application logs: Look in the console output
- Review error responses: They include detailed error messages
- Enable debug logging: Set `logging.level.com.paymentgateway=DEBUG` in application.yml
- Check H2 console: Verify data in database

## Production Checklist

Before deploying to production:

- [ ] Replace H2 with PostgreSQL/MySQL
- [ ] Configure real payment provider credentials
- [ ] Enable HTTPS/TLS
- [ ] Set up monitoring and alerting
- [ ] Configure backup and recovery
- [ ] Implement rate limiting
- [ ] Review security settings
- [ ] Set up CI/CD pipeline
- [ ] Load test the application
- [ ] Configure log aggregation

---

**Congratulations! You're now running a production-grade payment gateway abstraction! 🎉**
