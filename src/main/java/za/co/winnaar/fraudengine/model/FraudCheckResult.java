package za.co.winnaar.fraudengine.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/**
 * Accumulates fraud flags during rule evaluation.
 * Passed through the rules engine as a Fact; each triggered rule appends a FraudFlag.
 * After all rules fire, the caller inspects the collected flags.
 */

public class FraudCheckResult {

    private final UUID eventId;
    private final String transactionId;
    private final List<FraudFlag> flags = new ArrayList<>();

    public FraudCheckResult(UUID eventId, String transactionId) {
        this.eventId = eventId;
        this.transactionId = transactionId;
    }

    public void addFlag(FraudFlag flag) {
        flags.add(flag);
    }

    public UUID getEventId() {
        return eventId;
    }

    public String getTransactionId() {
        return transactionId;
    }

    public List<FraudFlag> getFlags() {
        return Collections.unmodifiableList(flags);
    }

    public boolean isFlagged() {
        return !flags.isEmpty();
    }

    public Severity highestSeverity() {
        return flags.stream()
                .map(FraudFlag::severity)
                .max(java.util.Comparator.comparingInt(Severity::ordinal))
                .orElse(null);
    }
}