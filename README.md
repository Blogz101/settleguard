# SettleGuard
![SettleGuard Dashboard](settleguardsh.png)

Transactional transfer and double-entry ledger engine built with Java 21, Spring Boot 3, and PostgreSQL. Includes an embedded settlement operations console at `http://localhost:8080` to test network retry deduplication and inspect ledger postings visually.

## Engineering Problem
Unreliable network links cause mobile clients and webhook producers to retry timed-out payment requests. Without request deduplication and row-level concurrency protection, retries result in duplicate debits and silent balance drift.

## Architecture & Design Trade-offs
- **Idempotency Keys (`Idempotency-Key` header):** Computes a SHA-256 fingerprint of the canonical transfer payload and persists it alongside the settled receipt. Replaying a key with an identical payload returns the original response without re-executing the debit; reusing a key with a modified payload returns `409 Conflict` (RFC 7807 `ProblemDetail`).
- **Double-Entry Bookkeeping:** Every transfer writes immutable `DEBIT` and `CREDIT` rows linked by a shared `transaction_ref` rather than mutating balances without an audit trail.
- **Optimistic Locking (`@Version`):** Prevents lost updates when concurrent transfers target the same source account without holding long-lived pessimistic database locks.
- **Database-First Integrity:** Monetary columns use `NUMERIC(19, 4)` with non-negative `CHECK` constraints managed through Flyway migrations.

## Running Locally

1. Start PostgreSQL:
```bash
docker compose up -d
```

2. Run the application:
```bash
mvn spring-boot:run
```

3. Open the visual settlement console in your browser:
```text
http://localhost:8080
```

## Running Tests
```bash
mvn test
```

## API Usage

Create an account:
```bash
curl -X POST http://localhost:8080/api/v1/accounts \
  -H "Content-Type: application/json" \
  -d '{
    "ownerHandle": "merchant_alpha",
    "currency": "NGN",
    "initialBalance": 250000.00
  }'
```

Execute an idempotent transfer:
```bash
curl -X POST http://localhost:8080/api/v1/transfers \
  -H "Content-Type: application/json" \
  -H "Idempotency-Key: req-98f12a-001" \
  -d '{
    "sourceHandle": "merchant_alpha",
    "destinationHandle": "logistics_partner",
    "amount": 15000.00
  }'
```
