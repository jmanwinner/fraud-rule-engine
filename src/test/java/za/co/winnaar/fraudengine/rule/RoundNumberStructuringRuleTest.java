package za.co.winnaar.fraudengine.rule;

import za.co.winnaar.fraudengine.config.FraudRuleProperties;
import za.co.winnaar.fraudengine.config.FraudRuleProperties.Structuring.Band;
import za.co.winnaar.fraudengine.event.TransactionEvent;
import za.co.winnaar.fraudengine.model.FraudCheckResult;
import za.co.winnaar.fraudengine.model.Severity;
import org.jeasy.rules.api.Facts;
import org.jeasy.rules.api.Rules;
import org.jeasy.rules.api.RulesEngine;
import org.jeasy.rules.core.DefaultRulesEngine;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for RoundNumberStructuringRule. Window is
 * [threshold - margin, threshold] = [R21,999.99, R24,999.99].
 */

class RoundNumberStructuringRuleTest {

    private final RulesEngine rulesEngine = new DefaultRulesEngine();
    private final Rules rules = new Rules(new RoundNumberStructuringRule(
            new FraudRuleProperties.Structuring(true, Map.of(
                    "ZAR", new Band(new BigDecimal("24999.99"), new BigDecimal("3000.00"))))));

    @Test
    void belowMargin_isNotFlagged() {
        FraudCheckResult result = evaluate(new BigDecimal("20000.00"));

        assertThat(result.isFlagged()).isFalse();
    }

    @Test
    void withinMargin_isFlaggedMedium() {
        FraudCheckResult result = evaluate(new BigDecimal("23500.00"));

        assertThat(result.isFlagged()).isTrue();
        assertThat(result.highestSeverity()).isEqualTo(Severity.MEDIUM);
        assertThat(result.getFlags().get(0).ruleName()).isEqualTo("ROUND_NUMBER_STRUCTURING");
    }

    @Test
    void atThreshold_isFlagged() {
        FraudCheckResult result = evaluate(new BigDecimal("24999.99"));

        assertThat(result.isFlagged()).isTrue();
    }

    @Test
    void aboveThreshold_isNotFlaggedByThisRule() {
        // Deliberately just over the threshold - structuring behaviour
        // is staying under it, so above it is out of scope for this rule
        FraudCheckResult result = evaluate(new BigDecimal("25000.00"));

        assertThat(result.isFlagged()).isFalse();
    }

    @Test
    void currencyWithoutThreshold_isNotFlagged() {
        // Inside the ZAR window as a number, but there's no USD reporting threshold configured
        FraudCheckResult result = evaluate(new BigDecimal("23500.00"), "USD");

        assertThat(result.isFlagged()).isFalse();
    }

    private FraudCheckResult evaluate(BigDecimal amount) {
        return evaluate(amount, "ZAR");
    }

    private FraudCheckResult evaluate(BigDecimal amount, String currency) {
        TransactionEvent event = sampleEvent(amount, currency);
        FraudCheckResult result = new FraudCheckResult(event.eventId(), event.transactionId());

        Facts facts = new Facts();
        facts.put("transaction", event);
        facts.put("fraudResult", result);

        rulesEngine.fire(rules, facts);
        return result;
    }

    private TransactionEvent sampleEvent(BigDecimal amount, String currency) {
        return new TransactionEvent(
                UUID.randomUUID(),
                UUID.randomUUID(),
                "txn_test",
                Instant.parse("2026-07-14T12:00:00Z"), // midday SAST - avoids OddHourTransactionRule
                amount,
                currency,
                "ELECTRONICS",
                new TransactionEvent.Merchant("Test Merchant", "5732"),
                new TransactionEvent.Location("ZA", "Johannesburg", -26.2041, 28.0473),
                "CARD",
                "4242"
        );
    }
}