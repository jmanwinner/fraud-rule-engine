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
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for OddHourTransactionRule. The rule window is 02:00-05:00
 * SAST (UTC+2), so UTC timestamps in the test data are offset accordingly.
 */

class OddHourTransactionRuleTest {

    private final RulesEngine rulesEngine = new DefaultRulesEngine();
    private final Rules rules = new Rules(new OddHourTransactionRule(
            new FraudRuleProperties.OddHour(true, ZoneId.of("Africa/Johannesburg"), LocalTime.of(2, 0), LocalTime.of(5, 0))));

    @Test
    void insideWindow_isFlaggedLow() {
        // 03:30 SAST = 01:30 UTC
        FraudCheckResult result = evaluate(Instant.parse("2026-07-14T01:30:00Z"));

        assertThat(result.isFlagged()).isTrue();
        assertThat(result.highestSeverity()).isEqualTo(Severity.LOW);
        assertThat(result.getFlags().get(0).ruleName()).isEqualTo("ODD_HOUR_TRANSACTION");
    }

    @Test
    void justBeforeWindow_isNotFlagged() {
        // 01:59 SAST = 23:59 UTC (previous day)
        FraudCheckResult result = evaluate(Instant.parse("2026-07-13T23:59:00Z"));

        assertThat(result.isFlagged()).isFalse();
    }

    @Test
    void atWindowEnd_isNotFlagged() {
        // 05:00 SAST exactly = window end, exclusive
        FraudCheckResult result = evaluate(Instant.parse("2026-07-14T03:00:00Z"));

        assertThat(result.isFlagged()).isFalse();
    }

    @Test
    void atWindowStart_isFlagged() {
        // 02:00 SAST exactly = window start, inclusive
        FraudCheckResult result = evaluate(Instant.parse("2026-07-14T00:00:00Z"));

        assertThat(result.isFlagged()).isTrue();
    }

    private FraudCheckResult evaluate(Instant timestamp) {
        TransactionEvent event = sampleEvent(timestamp);
        FraudCheckResult result = new FraudCheckResult(event.eventId(), event.transactionId());

        Facts facts = new Facts();
        facts.put("transaction", event);
        facts.put("fraudResult", result);

        rulesEngine.fire(rules, facts);
        return result;
    }

    private TransactionEvent sampleEvent(Instant timestamp) {
        return new TransactionEvent(
                UUID.randomUUID(),
                UUID.randomUUID(),
                "txn_test",
                timestamp,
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