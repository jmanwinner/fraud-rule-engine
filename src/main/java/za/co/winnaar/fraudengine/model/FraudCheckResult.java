package za.co.winnaar.fraudengine.model;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/**
 * Accumulates fraud flags during rule evaluation.
 * Passed through the rules engine as a Fact; each triggered rule appends a FraudFlag.
 * After all rules fire, the caller inspects the collected flags.
 */

@RequiredArgsConstructor
public class FraudCheckResult {

    @Getter
    private final UUID eventId;

    @Getter
    private final String transactionId;

    private final List<FraudFlag> flags = new ArrayList<>();

    public void addFlag(FraudFlag flag) {
        flags.add(flag);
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
                .max(Comparator.comparingInt(Severity::ordinal))
                .orElse(null);
    }
}
