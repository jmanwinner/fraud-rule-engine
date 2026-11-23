package za.co.winnaar.fraudengine.rule;

import za.co.winnaar.fraudengine.config.FraudRuleProperties;
import za.co.winnaar.fraudengine.event.TransactionEvent;
import za.co.winnaar.fraudengine.model.FraudCheckResult;
import za.co.winnaar.fraudengine.model.Severity;
import org.jeasy.rules.api.Facts;
import org.jeasy.rules.api.Rules;
import org.jeasy.rules.api.RulesEngine;
import org.jeasy.rules.core.DefaultRulesEngine;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for VelocityCheckRule.
 * Threshold: >5 transactions in 10 minutes.
 */

class VelocityCheckRuleTest {

    private final RulesEngine rulesEngine = new DefaultRulesEngine();
    private final Rules rules = new Rules(new VelocityCheckRule(
            new FraudRuleProperties.Velocity(true, 5, Duration.ofMinutes(10))));

    @Test
    void atOrBelowThreshold_isNotFlagged() {
        FraudCheckResult result = evaluate(5L);

        assertThat(result.isFlagged()).isFalse();
    }

    @Test
    void aboveThreshold_isFlaggedHigh() {
        FraudCheckResult result = evaluate(6L);

        assertThat(result.isFlagged()).isTrue();
        assertThat(result.highestSeverity()).isEqualTo(Severity.HIGH);
        assertThat(result.getFlags().get(0).ruleName()).isEqualTo("VELOCITY_CHECK");
    }

    @Test
    void missingRecentTransactionCountFact_isNotFlagged() {
        // Defensive case: if "recentTransactionCount" is missing,
        // the rule must fail safe (not flag) instead of throwing NPE.
        // We simulate this by not adding the key; Facts.get() then returns null.

        Facts facts = new Facts();
        TransactionEvent event = sampleEvent();
        FraudCheckResult result = new FraudCheckResult(event.eventId(), event.transactionId());
        facts.put("transaction", event);
        facts.put("fraudResult", result);
        // "recentTransactionCount" deliberately not added

        rulesEngine.fire(rules, facts);

        assertThat(result.isFlagged()).isFalse();
    }

    private FraudCheckResult evaluate(Long recentTransactionCount) {
        TransactionEvent event = sampleEvent();
        FraudCheckResult result = new FraudCheckResult(event.eventId(), event.transactionId());

        Facts facts = new Facts();
        facts.put("transaction", event);
        facts.put("fraudResult", result);
        facts.put("recentTransactionCount", recentTransactionCount);

        rulesEngine.fire(rules, facts);
        return result;
    }

    private TransactionEvent sampleEvent() {
        return new TransactionEvent(
                UUID.randomUUID(),
                UUID.randomUUID(),
                "txn_test",
                Instant.parse("2026-07-14T12:00:00Z"),
                new BigDecimal("500.00"), // low value - avoids also tripping HighValueTransactionRule
                "ZAR",
                "GROCERIES",
                new TransactionEvent.Merchant("Test Merchant", "5411"),
                new TransactionEvent.Location("ZA", "Cape Town", -33.9249, 18.4241),
                "CARD",
                "4242"
        );
    }
}