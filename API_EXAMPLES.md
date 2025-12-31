# API Examples

This document provides examples of how to use the Payment Gateway Abstraction API.

## Table of Contents
1. [Payment Operations](#payment-operations)
2. [Webhook Setup](#webhook-setup)
3. [Reconciliation](#reconciliation)

## Payment Operations

### Create a Payment with Stripe

```bash
curl -X POST http://localhost:8080/api/v1/payments \
  -H "Content-Type: application/json" \
  -d '{
    "idempotencyKey": "unique-payment-001",
    "provider": "STRIPE",
    "amount": 99.99,
    "currency": "USD",
    "customerEmail": "customer@example.com",
    "description": "Premium subscription",
    "captureImmediately": true,
    "metadata": {
      "orderId": "ORD-12345",
      "customerId": "CUST-789"
    }
  }'
```

**Response:**
```json
{
  "id": 1,
  "idempotencyKey": "unique-payment-001",
  "provider": "STRIPE",
  "providerPaymentId": "pi_3MtwBwLkdIwHu7ix0SNQ0W4T",
  "amount": 99.99,
  "currency": "USD",
  "status": "COMPLETED",
  "customerEmail": "customer@example.com",
  "description": "Premium subscription",
  "createdAt": "2024-01-15T10:30:00",
  "updatedAt": "2024-01-15T10:30:01"
}
```

### Create a Payment with PayPal

```bash
curl -X POST http://localhost:8080/api/v1/payments \
  -H "Content-Type: application/json" \
  -d '{
    "idempotencyKey": "unique-payment-002",
    "provider": "PAYPAL",
    "amount": 149.99,
    "currency": "USD",
    "customerEmail": "buyer@example.com",
    "description": "Product purchase",
    "captureImmediately": false
  }'
```

### Get Payment Details

```bash
curl http://localhost:8080/api/v1/payments/1
```

### Capture an Authorized Payment

```bash
curl -X POST http://localhost:8080/api/v1/payments/1/capture
```

### Refund a Payment

```bash
curl -X POST http://localhost:8080/api/v1/payments/refund \
  -H "Content-Type: application/json" \
  -d '{
    "paymentId": "pi_3MtwBwLkdIwHu7ix0SNQ0W4T",
    "amount": 49.99,
    "reason": "Customer requested refund",
    "idempotencyKey": "refund-001"
  }'
```

## Webhook Setup

### Configure Webhooks in Provider Dashboard

#### Stripe
1. Go to Stripe Dashboard → Developers → Webhooks
2. Add endpoint: `https://your-domain.com/api/v1/webhooks/stripe`
3. Select events:
   - `payment_intent.succeeded`
   - `payment_intent.payment_failed`
   - `charge.refunded`
4. Copy the webhook signing secret to environment variable

#### PayPal
1. Go to PayPal Developer Dashboard → Applications
2. Select your app → Webhooks
3. Add webhook URL: `https://your-domain.com/api/v1/webhooks/paypal`
4. Subscribe to events:
   - `PAYMENT.CAPTURE.COMPLETED`
   - `PAYMENT.CAPTURE.DENIED`
   - `PAYMENT.CAPTURE.REFUNDED`

#### Square
1. Go to Square Developer Dashboard → Webhooks
2. Add webhook URL: `https://your-domain.com/api/v1/webhooks/square`
3. Subscribe to events:
   - `payment.created`
   - `payment.updated`
   - `refund.created`

### Test Webhook Locally with ngrok

```bash
# Start ngrok
ngrok http 8080

# Use the ngrok URL for webhook configuration
# Example: https://abc123.ngrok.io/api/v1/webhooks/stripe
```

## Reconciliation

### Run Manual Reconciliation

```bash
curl -X POST "http://localhost:8080/api/v1/reconciliation/run?provider=STRIPE&start=2024-01-01T00:00:00&end=2024-01-31T23:59:59"
```

### Get Reconciliation Report

```bash
curl "http://localhost:8080/api/v1/reconciliation/report?provider=STRIPE&start=2024-01-01T00:00:00&end=2024-01-31T23:59:59"
```

**Response:**
```json
[
  {
    "id": 1,
    "provider": "STRIPE",
    "providerTransactionId": "pi_3MtwBwLkdIwHu7ix0SNQ0W4T",
    "status": "MATCHED",
    "ourAmount": 99.99,
    "providerAmount": 99.99,
    "discrepancyAmount": 0.00,
    "notes": "Payment reconciled successfully",
    "reconciliationDate": "2024-01-16T02:00:00"
  }
]
```

### Get All Discrepancies

```bash
curl http://localhost:8080/api/v1/reconciliation/discrepancies
```

### Get Unmatched Records

```bash
curl http://localhost:8080/api/v1/reconciliation/unmatched
```

## Error Handling Examples

### Invalid Request (Validation Error)

```bash
curl -X POST http://localhost:8080/api/v1/payments \
  -H "Content-Type: application/json" \
  -d '{
    "provider": "STRIPE",
    "amount": -10.00,
    "currency": "US"
  }'
```

**Response (400 Bad Request):**
```json
{
  "timestamp": "2024-01-15T10:30:00",
  "status": 400,
  "error": "Validation Failed",
  "message": "Invalid request parameters",
  "path": "/api/v1/payments",
  "validationErrors": {
    "amount": "Amount must be greater than 0",
    "currency": "Currency must be 3 characters",
    "idempotencyKey": "Idempotency key is required"
  }
}
```

### Idempotency Conflict

```bash
# Send the same request twice with same idempotency key but different data
curl -X POST http://localhost:8080/api/v1/payments \
  -H "Content-Type: application/json" \
  -d '{
    "idempotencyKey": "duplicate-key",
    "provider": "STRIPE",
    "amount": 100.00,
    "currency": "USD"
  }'

# Second request with same key but different amount
curl -X POST http://localhost:8080/api/v1/payments \
  -H "Content-Type: application/json" \
  -d '{
    "idempotencyKey": "duplicate-key",
    "provider": "STRIPE",
    "amount": 200.00,
    "currency": "USD"
  }'
```

**Response (409 Conflict):**
```json
{
  "timestamp": "2024-01-15T10:30:00",
  "status": 409,
  "error": "Idempotency Error",
  "message": "Idempotency key conflict: same key used for different request",
  "errorCode": "IDEMPOTENCY_ERROR",
  "path": "/api/v1/payments"
}
```

## Monitoring

### Health Check

```bash
curl http://localhost:8080/api/v1/health
```

### Actuator Endpoints

```bash
# Application health
curl http://localhost:8080/actuator/health

# Metrics
curl http://localhost:8080/actuator/metrics

# Prometheus metrics
curl http://localhost:8080/actuator/prometheus
```

## Integration Testing

### Complete Payment Flow

```bash
#!/bin/bash

# 1. Create a payment
PAYMENT_RESPONSE=$(curl -s -X POST http://localhost:8080/api/v1/payments \
  -H "Content-Type: application/json" \
  -d '{
    "idempotencyKey": "test-payment-'$(date +%s)'",
    "provider": "STRIPE",
    "amount": 100.00,
    "currency": "USD",
    "customerEmail": "test@example.com",
    "description": "Test payment"
  }')

echo "Payment Response: $PAYMENT_RESPONSE"

# Extract payment ID
PAYMENT_ID=$(echo $PAYMENT_RESPONSE | jq -r '.id')
echo "Payment ID: $PAYMENT_ID"

# 2. Get payment details
curl -s http://localhost:8080/api/v1/payments/$PAYMENT_ID | jq

# 3. Refund the payment
curl -s -X POST http://localhost:8080/api/v1/payments/refund \
  -H "Content-Type: application/json" \
  -d '{
    "paymentId": "'"$(echo $PAYMENT_RESPONSE | jq -r '.providerPaymentId')"'",
    "amount": 50.00,
    "reason": "Test refund",
    "idempotencyKey": "refund-'$(date +%s)'"
  }' | jq
```

## Postman Collection

Import this JSON into Postman for a ready-to-use collection:

```json
{
  "info": {
    "name": "Payment Gateway API",
    "schema": "https://schema.getpostman.com/json/collection/v2.1.0/collection.json"
  },
  "item": [
    {
      "name": "Create Payment",
      "request": {
        "method": "POST",
        "header": [{"key": "Content-Type", "value": "application/json"}],
        "body": {
          "mode": "raw",
          "raw": "{\n  \"idempotencyKey\": \"{{$guid}}\",\n  \"provider\": \"STRIPE\",\n  \"amount\": 99.99,\n  \"currency\": \"USD\",\n  \"customerEmail\": \"test@example.com\"\n}"
        },
        "url": {"raw": "http://localhost:8080/api/v1/payments"}
      }
    }
  ]
}
```
