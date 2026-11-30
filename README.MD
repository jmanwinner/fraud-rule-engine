# Fraud Rule Engine

A Spring Boot service that evaluates incoming, categorized transaction events against a
configurable set of fraud rules, flags suspicious transactions, and stores the results for
retrieval via a REST API.

> Just want to try it? See [QUICKSTART.md](QUICKSTART.md) - URLs, credentials and copy-paste requests.

---

## Table of contents

- [Architecture overview](#architecture-overview)
- [Tech stack](#tech-stack)
- [Prerequisites](#prerequisites)
- [Running the service](#running-the-service)
  - [Option A: Docker Compose (recommended)](#option-a-docker-compose-recommended)
  - [Option B: Run locally with Maven](#option-b-run-locally-with-maven)
- [Security](#security)
- [Kafka input](#kafka-input)
- [API reference](#api-reference)
- [Sample events](#sample-events)
- [Fraud rules](#fraud-rules)
- [Configuring rules](#configuring-rules)
- [Testing](#testing)
- [Design decisions](#design-decisions)
- [Project structure](#project-structure)

---

## Architecture overview

```mermaid
flowchart TD
    Client([API client]) -->|HTTP Basic| Security[Spring Security]
    Probes([Health checks]) -->|no auth| Actuator[Actuator<br/>liveness / readiness]
    Security --> Controller[TransactionEventController<br/>validates the payload]
    Controller -.->|exceptions| Handler[GlobalExceptionHandler<br/>ErrorResponse body]
    Controller --> Service[FraudEvaluationService]
    Producer([Event producer]) -->|topic transaction-events,<br/>keyed by customerId| Listener[TransactionEventListener<br/>validates the payload]
    Listener --> Service
    Listener -.->|failed after retries| DLT[(transaction-events.DLT)]

    Service -->|1. save raw event| Events
    Service -->|2. count recent events,<br/>if velocity rule on| Counter[VelocityCounter]
    Counter -->|sorted set per customer| Redis[(Redis)]
    Counter -.->|Redis down| Events
    Service -->|3. fire rules| Engine[Easy Rules engine<br/>HighValue, OddHour, Structuring,<br/>Velocity, UnsupportedCurrency]
    Service -->|4. save alert if flagged| Alerts
    Service -.->|GET reads alerts| Alerts

    subgraph Postgres[PostgreSQL]
        Events[(transaction_events)]
        Alerts[(fraud_alerts)]
    end
```

Every incoming event is recorded in `transaction_events`, whether or not it was flagged -
this is what lets history-dependent rules (like the velocity check) query recent activity.
`fraud_alerts` only stores events that were actually flagged, and is what the retrieval
endpoints query. Steps 1 and 4 run in one transaction - if the alert can't be saved, the event
is rolled back too.

## Tech stack

| Concern              | Choice                                    |
|-----------------------|--------------------------------------------|
| Language / runtime     | Java 21                                    |
| Framework              | Spring Boot 4.2.0 (Web, Data JPA, Validation, Actuator) |
| Database                | PostgreSQL 16                              |
| Velocity counts         | Redis 7 (sorted set per customer, falls back to Postgres) |
| Messaging               | Apache Kafka 3.8 (KRaft), Spring Kafka - second input next to REST |
| Schema migrations       | Flyway                                      |
| Rule engine              | [Easy Rules](https://github.com/j-easy/easy-rules) (`easy-rules-core`) |
| API documentation         | springdoc-openapi (Swagger UI)              |
| Security                  | Spring Security, HTTP Basic                 |
| Containerization           | Docker, Docker Compose (multi-stage build)  |
| Testing                     | JUnit 5, AssertJ, Testcontainers (real Postgres for integration tests) |

## Prerequisites

- **Docker Engine + Docker Compose** (recommended path - no other local installs needed)
  - On Windows/Mac, Docker Desktop bundles both
- *or*, for running without Docker:
  - JDK 21
  - Maven 3.9+
  - A local PostgreSQL 16 instance
  - Redis 7 (optional - without it the velocity check falls back to Postgres)
  - Kafka (optional if you only use the REST API - the listener just keeps retrying to connect)

## Running the service

### Option A: Docker Compose (recommended)

This builds the application image and starts it alongside Postgres, Redis and Kafka with a
single command. Flyway migrations run automatically on startup.

```bash
docker compose up --build
```

The API will be available at `http://localhost:8080`.
Swagger UI: `http://localhost:8080/swagger-ui.html` (log in with the API credentials)
Health: `http://localhost:8080/actuator/health` (probes at `/actuator/health/liveness` and
`/actuator/health/readiness`)
Kafka UI: `http://localhost:8090` (topics, messages and the dead letter topic)
Postgres is exposed on `localhost:5433`, so it doesn't clash with a local install on 5432.

To stop and remove the containers:

```bash
docker compose down
```

To also wipe the Postgres data volume (clean slate):

```bash
docker compose down -v
```

### Option B: Run locally with Maven

1. Start a local Postgres instance with a database matching the settings below (or override
   via environment variables - see table).

2. Run:

   ```bash
   mvn spring-boot:run
   ```

**Configuration (environment variables, all optional - shown with their defaults):**

| Variable        | Default        | Description                  |
|------------------|-----------------|--------------------------------|
| `DB_HOST`         | `localhost`      | Postgres host                    |
| `DB_PORT`          | `5432`            | Postgres port                     |
| `DB_NAME`           | `fraud_engine`     | Database name                       |
| `DB_USERNAME`        | `fraud_engine`      | Database user                         |
| `DB_PASSWORD`         | `fraud_engine`       | Database password                       |
| `REDIS_HOST`           | `localhost`           | Redis host                                |
| `REDIS_PORT`           | `6379`                | Redis port                                |
| `API_USERNAME`         | `admin`               | API user (HTTP Basic)                     |
| `API_PASSWORD`         | `admin`               | API password (HTTP Basic)                 |
| `KAFKA_BOOTSTRAP_SERVERS` | `localhost:9092`   | Kafka broker(s)                           |
| `SERVER_PORT`          | `8080`                | Port the API listens on                   |

## Kafka input

Transaction events can also be published to Kafka instead of calling the REST API. Both go
through the same `FraudEvaluationService`, so the rules, storage and alerts are identical.

- **Topic `transaction-events`**, 3 partitions, keyed by `customerId` - a customer's events
  always land on the same partition, so they're processed in order. Partitions are what let
  more consumers process in parallel (`spring.kafka.listener.concurrency: 3`).
- **Same JSON and validation as REST** - the listener uses the app's `JsonMapper` and the
  same `@Valid` rules on `TransactionEvent`.
- **Retries, then a dead letter topic** - a failure (e.g. the database is down) is retried 3
  times a second apart, then the message is published to `transaction-events.DLT` so it isn't
  lost and doesn't block the partition. Broken JSON or a failed validation goes straight to the
  DLT, since retrying won't fix it.
- **Duplicates are skipped** - Kafka delivers at least once, so the same event can arrive
  twice (e.g. after a consumer rebalance). A duplicate `eventId` is logged and skipped, which
  makes the consumer idempotent.
- **Configurable** - topic, partitions, replicas and the retry interval and attempts are set
  under `fraud.kafka` in `application.yml` (replicas would be 3 in production). The dead letter
  topic is always `<topic>.DLT`.
- **Security** - locally the broker runs PLAINTEXT for simplicity.

Publish an event (the part before `|` is the key):

```powershell
('a1c9e8b0-1234-4abc-9def-0987654321ab|{"eventId":"' + [guid]::NewGuid() + '","customerId":"a1c9e8b0-1234-4abc-9def-0987654321ab","transactionId":"txn_1","timestamp":"2026-07-16T14:00:00Z","amount":84500.00,"currency":"ZAR","category":"ELECTRONICS","merchant":{"name":"Shop","mcc":"5732"},"location":{"country":"ZA","city":"Johannesburg","latitude":-26.2,"longitude":28.0},"paymentMethod":"CARD"}') | docker exec -i fraud-engine-kafka /opt/kafka/bin/kafka-console-producer.sh --bootstrap-server localhost:9092 --topic transaction-events --property parse.key=true --property "key.separator=|"
```

Read the dead letter topic (the headers show why each message failed):

```bash
docker exec -it fraud-engine-kafka /opt/kafka/bin/kafka-console-consumer.sh --bootstrap-server localhost:9092 --topic transaction-events.DLT --from-beginning --property print.headers=true
```

## Security

All `/api/**` endpoints and Swagger UI need HTTP Basic credentials (`API_USERNAME` /
`API_PASSWORD`), otherwise they return `401`. Only the health probes stay open.

```bash
curl -u admin:admin \
  http://localhost:8080/api/v1/transaction-events/customers/a1c9e8b0-1234-4abc-9def-0987654321ab
```

Basic auth keeps the assessment easy to run. In production these are service-to-service
APIs, so I'd secure them with mutual TLS (client certificates via keystore/truststore) at the
gateway or in the service, with Keycloak for anything user-facing.

## API reference

Full interactive documentation is available via Swagger UI once the service is running, at
`/swagger-ui.html` (same credentials as the API - see [Security](#security)).
Summary below.

### `POST /api/v1/transaction-events`

Submits a categorized transaction event for fraud evaluation. Runs synchronously against
the configured rule set and returns the outcome.

**Request body:**

```json
{
  "eventId": "b3f1e2a0-9c2d-4e5a-8f11-2f7a6d9c1234",
  "customerId": "a1c9e8b0-1234-4abc-9def-0987654321ab",
  "transactionId": "txn_8827364",
  "timestamp": "2026-07-12T14:32:00Z",
  "amount": 84500.00,
  "currency": "ZAR",
  "category": "ELECTRONICS",
  "merchant": { "name": "Incredible Connection", "mcc": "5732" },
  "location": { "country": "ZA", "city": "Johannesburg", "latitude": -26.2041, "longitude": 28.0473 },
  "paymentMethod": "CARD",
  "cardLast4": "4242"
}
```

**Response `200 OK`:**

```json
{
  "eventId": "b3f1e2a0-9c2d-4e5a-8f11-2f7a6d9c1234",
  "transactionId": "txn_8827364",
  "flagged": true,
  "highestSeverity": "MEDIUM",
  "flags": [
    {
      "ruleName": "HIGH_VALUE_TRANSACTION",
      "severity": "MEDIUM",
      "reason": "Transaction amount ZAR 84500.00 exceeds the 50000.00 threshold"
    }
  ]
}
```

Other responses: `400` (payload failed validation), `409` (an event with this `eventId` was
already processed), `500` (unexpected error - generic message only, details are logged).

### `GET /api/v1/transaction-events/{eventId}`

Retrieves the stored fraud alert for a specific event.

Responses: `200` (alert found), `404` (no alert exists for this eventId - either the event
was never submitted, or it was submitted but not flagged).

### `GET /api/v1/transaction-events/customers/{customerId}`

Retrieves a paginated list of all fraud alerts raised for a customer, newest first by
default.

**Query parameters:** `page` (default `0`), `size` (default `20`, max `100` - anything
larger is capped to 100), `sort` (e.g. `createdAt,asc`).

Returns `200` with an empty page if the customer has no alerts (not a `404` - the customer
resource conceptually exists regardless of alert count).

## Sample events

`src/main/resources/samples/` contains ready-to-use request bodies for manually exercising
each rule via Swagger UI or `curl` - useful for a quick, targeted check without having to
hand-craft a payload for a specific rule.

| File | Demonstrates |
|---|---|
| `HighValueTransactionRule_Event.json` | Amount above the high-value threshold |
| `OddHourTransactionRule_Event.json` | Timestamp inside the 02:00-05:00 SAST window |
| `RoundNumberStructuringRule_Event.json` | Amount just under the structuring threshold |
| `VelocityCheckRule_Event.txt` | Instructions only - this rule needs multiple requests in quick succession, not a single payload, so submit any valid event more than 5 times within 10 minutes for the same `customerId` |
| `PassAllRules_Event.json` | A clean transaction that doesn't trigger any rule - useful as a baseline/negative-control check |

## Fraud rules

Four rules currently ship with the engine, covering four independent detection strategies,
plus one that flags currencies the engine has no thresholds for:

| Rule                          | Trigger                                                                              | Severity          |
|--------------------------------|--------------------------------------------------------------------------------------|--------------------|
| `HighValueTransactionRule`       | Amount ≥ R50,000 (`MEDIUM`), ≥ R150,000 (`HIGH`) - USD has its own thresholds        | MEDIUM / HIGH        |
| `OddHourTransactionRule`          | Transaction occurs between 02:00-05:00 SAST                                          | LOW                    |
| `RoundNumberStructuringRule`        | ZAR amount falls between R21,999.99–R24,999.99, a classic "structuring" evasion pattern | MEDIUM            |
| `VelocityCheckRule`                  | Customer has more than 5 transactions in a rolling 10-minute window                  | HIGH                    |
| `UnsupportedCurrencyRule`            | Currency has no thresholds configured (e.g. EUR)                                     | LOW                     |

**Currency:** amount thresholds are configured per currency (ZAR and USD). A transaction in
any other currency isn't compared against rand limits - the amount rules skip it and it gets
an `UNSUPPORTED_CURRENCY` flag instead, so it doesn't pass through as clean. The structuring
rule is ZAR only, since the reporting threshold is a South African one.

A transaction can trigger multiple rules simultaneously - all matching rules fire, not just
the first one, so `flags` in the response may contain more than one entry.

**Not implemented (documented here as a known extension point):**

- *Category-scoped rule sets* - every transaction is currently evaluated against the same
  rules regardless of its `category` field.

## Configuring rules

Each rule has its own block under `fraud.rules` in `application.yml`, with an `enabled` flag
and its thresholds - nothing is hardcoded in the rule classes:

```yaml
fraud:
  rules:
    high-value:
      enabled: true
      thresholds:
        ZAR:
          medium-threshold: 50000.00
          high-threshold: 150000.00
        USD:
          medium-threshold: 2800.00
          high-threshold: 8500.00
    odd-hour:
      enabled: true
      zone: Africa/Johannesburg
      window-start: "02:00"
      window-end: "05:00"
    structuring:
      enabled: true
      thresholds:
        ZAR:
          threshold: 24999.99
          margin: 3000.00
    velocity:
      enabled: true
      max-transactions: 5
      window: 10m
    unsupported-currency:
      enabled: true
```

To disable a rule, set `enabled: false` - a disabled rule isn't registered with the engine.
Any value can be overridden per environment without a rebuild, e.g.
`FRAUD_RULES_VELOCITY_MAXTRANSACTIONS=10` or `FRAUD_RULES_VELOCITY_ENABLED=false`.

To add a new rule, write a class in the `rule` package that implements `FraudRule` and uses
the Easy Rules `@Condition`/`@Action` pattern, add its settings to `FraudRuleProperties`, and
add a `@Bean` method for it in `RulesEngineConfig`.

## Testing

**Automated tests: 36 tests, all passing.**

```bash
mvn test
```

**Unit tests** (one class per rule, 19 tests total) - fast, no Spring context, no database.
Each constructs `Facts` directly and fires a real Easy Rules `DefaultRulesEngine` against a
single rule in isolation:

- `HighValueTransactionRuleTest` - threshold boundaries (below/at/above medium and high),
  USD thresholds, and a currency without thresholds not firing
- `VelocityCheckRuleTest` - threshold boundary, plus a defensive case proving the rule
  fails safe (doesn't flag) if the service layer ever fails to inject the
  `recentTransactionCount` fact
- `OddHourTransactionRuleTest` - window boundaries, including the UTC/SAST offset
- `RoundNumberStructuringRuleTest` - margin boundaries around the set threshold, and a
  currency without a threshold not firing
- `UnsupportedCurrencyRuleTest` - ZAR/USD not flagged, EUR flagged LOW

**Config test** (`RulesEngineConfigTest`, 2 tests) - loads the real `application.yml` into a
minimal Spring context (no database) and checks all the rules are registered, and that a
disabled rule isn't.

**Controller test** (`TransactionEventControllerTest`, 4 tests) - `@WebMvcTest` with the service
mocked (no database or Docker), checks that a page size above 100 is capped to 100, that
unexpected errors return a generic 500 while client errors (bad UUID) still return 400, and
that a request without credentials gets a 401.

**Service test** (`VelocityCounterTest`, 1 test) - checks the velocity count falls back to
the database when Redis is down.

**Listener test** (`TransactionEventListenerTest`, 3 tests) - broken JSON and invalid events
fail without being evaluated (so they go to the DLT), and a duplicate event is skipped.

**Integration test** (`FraudRuleEngineIntegrationTest`, 7 tests) - exercises the full stack
end-to-end: submit → evaluate → persist → retrieve, plus the two error paths a client is
most likely to hit (invalid payload, duplicate submission), the velocity check through
Redis, an event published to Kafka ending up as a stored alert, a broken Kafka message ending
up on the dead letter topic, and that the health, liveness
and readiness endpoints are up. Uses Testcontainers to spin up a
real, throwaway Postgres 16, Redis 7 and Kafka container per run, so it genuinely exercises the Flyway
migrations and JSONB persistence - not a simplified in-memory substitute.

**Requires Docker running locally** (the integration test only - unit tests need nothing
beyond the JVM). If you hit `client version 1.32 is too old` on Docker Engine 29+, this is a
known Testcontainers 1.x / docker-java compatibility issue
([testcontainers-java#11210](https://github.com/testcontainers/testcontainers-java/issues/11210)).
The fix is already applied in this project via `src/test/resources/docker-java.properties`,
which pins the API version explicitly - no action needed, but worth knowing if the same
error shows up in a different environment.

**Manual / exploratory testing** is also available via Swagger UI (`/swagger-ui.html`) or
`curl`, as shown in [API reference](#api-reference) above - useful for quick checks without
running the full suite.

## Design decisions

A few choices worth calling out, since they were deliberate trade-offs rather than defaults:

- **`transaction_events` as a separate table from `fraud_alerts`.** History-dependent rules
  (velocity check) need every transaction,
  not just flagged ones. Persisting only flagged events would make those rules impossible to
  implement correctly.
- **One transaction per evaluation.** The raw event and its alert are saved together or not at
  all. If saving the alert fails, the event is rolled back too, so the client can safely retry
  with the same `eventId` instead of getting a `409` for an event that never got its alert.
- **Kafka and REST side by side.** REST gives an immediate answer (useful for checks in the
  payment flow and for demoing), Kafka absorbs bursts and keeps events safe when the database
  is down - they wait on the topic, get retried, and land on the DLT if they still fail.
- **Velocity counts in Redis.** Instead of a `COUNT` query on `transaction_events` for every
  event, `VelocityCounter` keeps a Redis sorted set per customer and trims it to the window.
  If Redis is down it falls back to the Postgres count. Postgres stays the source of truth.

## Project structure

```
src/main/java/za/co/winnaar/fraudengine/
├── FraudRuleEngineApplication.java
├── config/     - RulesEngineConfig, FraudRuleProperties, SecurityConfig, KafkaConfig
├── controller/ - REST controllers and response DTOs
├── model/      - JPA entities and internal domain objects (FraudCheckResult, etc.)
├── event/      - Inbound event DTO (TransactionEvent)
├── exception/  - GlobalExceptionHandler and custom exceptions
├── listener/   - TransactionEventListener (Kafka input)
├── repository/ - Spring Data JPA repositories
├── rule/       - Easy Rules rule classes
└── service/    - FraudEvaluationService (orchestration), VelocityCounter (Redis)

src/main/resources/
├── application.yml
├── db/migration/ - Flyway migrations (V1: fraud_alerts, V2: transaction_events)
└── samples/      - example event payloads for manual testing (see Sample events below)

src/test/java/za/co/winnaar/fraudengine/
├── FraudRuleEngineIntegrationTest.java
├── config/ - RulesEngineConfigTest
├── controller/ - TransactionEventControllerTest (web layer, service mocked)
├── listener/ - TransactionEventListenerTest
└── rule/ - one unit test class per rule
```