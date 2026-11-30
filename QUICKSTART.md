# Quick start

The full details are in the [README](README.MD). This page is the short version for getting to the samples quickly.

```bash
docker compose up --build -d
```

| What | Where | Credentials |
|---|---|---|
| Swagger UI | http://localhost:8080/swagger-ui.html | `admin` / `admin` (Authorize button) |
| Health | http://localhost:8080/actuator/health | none |
| Kafka UI | http://localhost:8090 | none |
| Postgres | `jdbc:postgresql://localhost:5433/fraud_engine` | `fraud_engine` / `fraud_engine` |
| Redis | `127.0.0.1:6379` | none |

## REST (PowerShell)

Every command generates its own `eventId`, so they can be run as often as you like.

**Passes all rules** - returns `"flagged": false`

```powershell
$body = '{"eventId":"' + [guid]::NewGuid() + '","customerId":"' + [guid]::NewGuid() + '","transactionId":"txn_clean","timestamp":"2026-11-30T10:00:00Z","amount":500.00,"currency":"ZAR","category":"GROCERIES","merchant":{"name":"Pick n Pay","mcc":"5411"},"location":{"country":"ZA","city":"Cape Town","latitude":-33.9249,"longitude":18.4241},"paymentMethod":"CARD","cardLast4":"1234"}'
$body | curl.exe -s -u admin:admin -H "Content-Type: application/json" -d "@-" http://localhost:8080/api/v1/transaction-events
```

**Fails high value** - `HIGH_VALUE_TRANSACTION`, MEDIUM

```powershell
$body = '{"eventId":"' + [guid]::NewGuid() + '","customerId":"' + [guid]::NewGuid() + '","transactionId":"txn_high_value","timestamp":"2026-11-30T10:00:00Z","amount":84500.00,"currency":"ZAR","category":"ELECTRONICS","merchant":{"name":"Incredible Connection","mcc":"5732"},"location":{"country":"ZA","city":"Johannesburg","latitude":-26.2041,"longitude":28.0473},"paymentMethod":"CARD","cardLast4":"4242"}'
$body | curl.exe -s -u admin:admin -H "Content-Type: application/json" -d "@-" http://localhost:8080/api/v1/transaction-events
```

**Fails velocity** - 6 events for one customer, the 6th gets `HIGH_VALUE_TRANSACTION` and `VELOCITY_CHECK`

```powershell
$customer = [guid]::NewGuid()
1..6 | ForEach-Object {
  $body = '{"eventId":"' + [guid]::NewGuid() + '","customerId":"' + $customer + '","transactionId":"txn_vel_' + $_ + '","timestamp":"' + (Get-Date).ToUniversalTime().ToString("yyyy-MM-ddTHH:mm:ssZ") + '","amount":84500.00,"currency":"ZAR","category":"ELECTRONICS","merchant":{"name":"Shop","mcc":"5732"},"location":{"country":"ZA","city":"Johannesburg","latitude":-26.2,"longitude":28.0},"paymentMethod":"CARD"}'
  $body | curl.exe -s -u admin:admin -H "Content-Type: application/json" -d "@-" http://localhost:8080/api/v1/transaction-events
  ""
}

# All alerts for that customer, newest first
curl.exe -s -u admin:admin "http://localhost:8080/api/v1/transaction-events/customers/$customer"
```

**Wrong credentials** - `401`

```powershell
curl.exe -i -u wrong:wrong "http://localhost:8080/api/v1/transaction-events/customers/$([guid]::NewGuid())"
```

**Mac / Linux (bash)** - one of the sample files

```bash
curl -u admin:admin -H "Content-Type: application/json" \
  --data-binary @src/main/resources/samples/HighValueTransactionRule_Event.json \
  http://localhost:8080/api/v1/transaction-events
```

The sample files have fixed `eventId`s, so sending one a second time returns `409` - that's the duplicate check.

## Kafka (Kafka UI)

Kafka UI → **Topics → transaction-events → Produce Message**. Use the `customerId` as the key.

**High value** - check it afterwards with `GET /api/v1/transaction-events/{eventId}`

Key: `a1c9e8b0-1234-4abc-9def-0987654321ab`

```json
{"eventId":"d4e5f6a7-0001-4b2c-8d3e-000000000001","customerId":"a1c9e8b0-1234-4abc-9def-0987654321ab","transactionId":"txn_kafka_1","timestamp":"2026-11-30T10:00:00Z","amount":84500.00,"currency":"ZAR","category":"ELECTRONICS","merchant":{"name":"Incredible Connection","mcc":"5732"},"location":{"country":"ZA","city":"Johannesburg","latitude":-26.2041,"longitude":28.0473},"paymentMethod":"CARD","cardLast4":"4242"}
```

Send it again unchanged and the app log shows `already processed, skipping` - duplicates are skipped, not sent to the DLT.

**Broken JSON** - goes straight to `transaction-events.DLT`, no retries. Open the message's **Headers** tab to see why it failed.

```
{"eventId": broken
```

**Invalid event** - valid JSON but required fields missing, also straight to the DLT (`ConstraintViolationException`)

```json
{"amount": 100.00}
```

**Load test** - 1,000 events with random customers, spread across the 3 partitions

```powershell
$lines = 1..1000 | ForEach-Object {
  $customer = [guid]::NewGuid()
  $amount = Get-Random -InputObject 500.00, 84500.00, 23999.99
  $customer.ToString() + '|{"eventId":"' + [guid]::NewGuid() + '","customerId":"' + $customer + '","transactionId":"txn_bulk_' + $_ + '","timestamp":"' + (Get-Date).ToUniversalTime().ToString("yyyy-MM-ddTHH:mm:ssZ") + '","amount":' + $amount + ',"currency":"ZAR","category":"ELECTRONICS","merchant":{"name":"Shop","mcc":"5732"},"location":{"country":"ZA","city":"Johannesburg","latitude":-26.2,"longitude":28.0},"paymentMethod":"CARD"}'
}
$lines | docker exec -i fraud-engine-kafka /opt/kafka/bin/kafka-console-producer.sh --bootstrap-server localhost:9092 --topic transaction-events --property parse.key=true --property "key.separator=|"
```

Watch **Consumers → fraud-rule-engine** in Kafka UI - the lag jumps to ~1,000 and drains back to 0
as the three consumer threads work through the partitions.