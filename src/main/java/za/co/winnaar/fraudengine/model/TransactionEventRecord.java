package za.co.winnaar.fraudengine.model;

import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Used to provide historical context for rules (e.g. velocity checks).
 * Unlike fraud_alerts, this table includes both flagged and unflagged events.
 */
@Entity
@Table(name = "transaction_events")
public class TransactionEventRecord {

    @Id
    @GeneratedValue
    private UUID id;

    @Column(name = "event_id", nullable = false, unique = true)
    private UUID eventId;

    @Column(name = "customer_id", nullable = false)
    private UUID customerId;

    @Column(name = "transaction_id", nullable = false, length = 100)
    private String transactionId;

    @Column(name = "amount", nullable = false, precision = 19, scale = 2)
    private BigDecimal amount;

    @Column(name = "currency", nullable = false, length = 3)
    private String currency;

    @Column(name = "occurred_at", nullable = false)
    private Instant occurredAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected TransactionEventRecord() {
        // required by JPA
    }

    public TransactionEventRecord(UUID eventId, UUID customerId, String transactionId,
                                   BigDecimal amount, String currency, Instant occurredAt) {
        this.eventId = eventId;
        this.customerId = customerId;
        this.transactionId = transactionId;
        this.amount = amount;
        this.currency = currency;
        this.occurredAt = occurredAt;
    }

    @PrePersist
    void onCreate() {
        this.createdAt = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public UUID getEventId() {
        return eventId;
    }

    public UUID getCustomerId() {
        return customerId;
    }

    public String getTransactionId() {
        return transactionId;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public String getCurrency() {
        return currency;
    }

    public Instant getOccurredAt() {
        return occurredAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}