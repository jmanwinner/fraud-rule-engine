package za.co.winnaar.fraudengine.model;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Column;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Enumerated;
import jakarta.persistence.EnumType;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "fraud_alerts")
public class FraudAlert {

    @Id
    @GeneratedValue
    private UUID id;

    @Column(name = "event_id", nullable = false, unique = true)
    private UUID eventId;

    @Column(name = "transaction_id", nullable = false, length = 100)
    private String transactionId;

    @Column(name = "customer_id", nullable = false)
    private UUID customerId;

    @Column(name = "amount", nullable = false, precision = 19, scale = 2)
    private BigDecimal amount;

    @Column(name = "currency", nullable = false, length = 3)
    private String currency;

    @Enumerated(EnumType.STRING)
    @Column(name = "highest_severity", nullable = false, length = 10)
    private Severity highestSeverity;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "flags", nullable = false, columnDefinition = "jsonb")
    private List<FraudFlag> flags;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected FraudAlert() {
        // required by JPA
    }

    public FraudAlert(UUID eventId, String transactionId, UUID customerId,
                       BigDecimal amount, String currency,
                       Severity highestSeverity, List<FraudFlag> flags) {
        this.eventId = eventId;
        this.transactionId = transactionId;
        this.customerId = customerId;
        this.amount = amount;
        this.currency = currency;
        this.highestSeverity = highestSeverity;
        this.flags = flags;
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

    public String getTransactionId() {
        return transactionId;
    }

    public UUID getCustomerId() {
        return customerId;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public String getCurrency() {
        return currency;
    }

    public Severity getHighestSeverity() {
        return highestSeverity;
    }

    public List<FraudFlag> getFlags() {
        return flags;
    }
    public Instant getCreatedAt() {
        return createdAt;
    }
}