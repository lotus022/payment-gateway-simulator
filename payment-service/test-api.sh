#!/bin/bash
# ==========================================================================
#  Day 2 — API Test Script
#  Tests the full payment lifecycle end-to-end using curl.
#
#  Usage:
#    chmod +x test-api.sh
#    ./test-api.sh
#
#  Requirements: payment-service running on localhost:8081
# ==========================================================================

BASE_URL="http://localhost:8081/api/v1/payments"
IDEMPOTENCY_KEY=$(uuidgen)   # generate a unique key (Mac/Linux)
# Windows alternative: use a fixed key like "test-key-001"

echo ""
echo "=========================================="
echo "  Payment Gateway API Test"
echo "  Idempotency Key: $IDEMPOTENCY_KEY"
echo "=========================================="

# ── STEP 1: Health Check ──────────────────────────────────────────────────
echo ""
echo "STEP 1: Health check"
curl -s http://localhost:8081/actuator/health | python3 -m json.tool
echo ""

# ── STEP 2: Initiate Payment ──────────────────────────────────────────────
echo "STEP 2: POST /payments — Initiate"
INITIATE_RESPONSE=$(curl -s -X POST "$BASE_URL" \
  -H "Content-Type: application/json" \
  -H "X-Idempotency-Key: $IDEMPOTENCY_KEY" \
  -d '{
    "merchantId":   "MERC_001",
    "amount":       "1500.00",
    "currency":     "INR",
    "bankCode":     "HDFC",
    "cardLastFour": "4242",
    "description":  "Order #ORD-789"
  }')

echo "$INITIATE_RESPONSE" | python3 -m json.tool
PAYMENT_ID=$(echo "$INITIATE_RESPONSE" | python3 -c "import sys,json; print(json.load(sys.stdin)['paymentId'])")
echo "→ paymentId: $PAYMENT_ID"

# ── STEP 3: Idempotency Test ──────────────────────────────────────────────
echo ""
echo "STEP 3: POST /payments again with SAME key (idempotency test)"
echo "Expected: same paymentId, no new DB row"
curl -s -X POST "$BASE_URL" \
  -H "Content-Type: application/json" \
  -H "X-Idempotency-Key: $IDEMPOTENCY_KEY" \
  -d '{
    "merchantId":   "MERC_001",
    "amount":       1500.00,
    "currency":     "INR",
    "bankCode":     "HDFC",
    "cardLastFour": "4242",
    "description":  "Order #ORD-789"
  }' | python3 -m json.tool

# ── STEP 4: Get Payment ───────────────────────────────────────────────────
echo ""
echo "STEP 4: GET /payments/$PAYMENT_ID"
curl -s "$BASE_URL/$PAYMENT_ID" | python3 -m json.tool

# ── STEP 5: Authorise ─────────────────────────────────────────────────────
echo ""
echo "STEP 5: POST /payments/$PAYMENT_ID/authorise"
curl -s -X POST "$BASE_URL/$PAYMENT_ID/authorise" | python3 -m json.tool

# ── STEP 6: Capture ───────────────────────────────────────────────────────
echo ""
echo "STEP 6: POST /payments/$PAYMENT_ID/capture"
curl -s -X POST "$BASE_URL/$PAYMENT_ID/capture" | python3 -m json.tool

# ── STEP 7: Get All Payments ──────────────────────────────────────────────
echo ""
echo "STEP 7: GET /payments (all)"
curl -s "$BASE_URL" | python3 -m json.tool

# ── STEP 8: Validation Error Test ────────────────────────────────────────
echo ""
echo "STEP 8: POST /payments — missing required fields (expect 400)"
curl -s -X POST "$BASE_URL" \
  -H "Content-Type: application/json" \
  -H "X-Idempotency-Key: bad-request-test" \
  -d '{
    "merchantId": ""
  }' | python3 -m json.tool

# ── STEP 9: Invalid State Transition ─────────────────────────────────────
echo ""
echo "STEP 9: POST /payments/$PAYMENT_ID/authorise again (expect 409)"
echo "Payment is already CAPTURED — authorise is invalid now"
curl -s -X POST "$BASE_URL/$PAYMENT_ID/authorise" | python3 -m json.tool

# ── STEP 10: Not Found ────────────────────────────────────────────────────
echo ""
echo "STEP 10: GET /payments/non-existent-id (expect 404)"
curl -s "$BASE_URL/non-existent-id-12345" | python3 -m json.tool

echo ""
echo "=========================================="
echo "  All tests complete!"
echo "=========================================="
