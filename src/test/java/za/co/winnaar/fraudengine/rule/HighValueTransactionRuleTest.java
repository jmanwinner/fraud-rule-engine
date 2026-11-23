package za.co.winnaar.fraudengine.rule;

import za.co.winnaar.fraudengine.config.FraudRuleProperties;
import za.co.winnaar.fraudengine.config.FraudRuleProperties.HighValue.Tiers;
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
 * Unit tests for HighValueTransactionRule.
 * Thresholds: MEDIUM ≥ R50,000, HIGH ≥ R150,000 and MEDIUM ≥ $2,800, HIGH ≥ $8,500.
 */

class HighValueTransactionRuleTest {

    private final RulesEngine rulesEngine = new DefaultRulesEngine();
    private final Rules rules = new Rules(new HighValueTransactionRule(
            new FraudRuleProperties.HighValue(true, Map.of(
                    "ZAR", new Tiers(new BigDecimal("50000.00"), new BigDecimal("150000.00")),
                    "USD", new Tiers(new BigDecimal("2800.00"), new BigDecimal("8500.00"))))));

    @Test
    void belowMediumThreshold_isNotFlagged() {
        FraudCheckResult result = evaluate(amount("49999.99"));

        assertThat(result.isFlagged()).isFalse();
    }

    @Test
    void atMediumThreshold_isFlaggedMedium() {
        FraudCheckResult result = evaluate(amount("50000.00"));

        assertThat(result.isFlagged()).isTrue();
        assertThat(result.highestSeverity()).isEqualTo(Severity.MEDIUM);
    }

    @Test
    void atHighThreshold_isFlaggedHigh() {
        FraudCheckResult result = evaluate(amount("150000.00"));

        assertThat(result.isFlagged()).isTrue();
        assertThat(result.getFlags().get(0).ruleName()).isEqualTo("HIGH_VALUE_TRANSACTION");
        assertThat(result.highestSeverity()).isEqualTo(Severity.HIGH);
    }

    @Test
    void usdAmount_usesUsdThresholds() {
        // $9,000 is way below R50,000 as a number, but above the USD high threshold
        FraudCheckResult result = evaluate(amount("9000.00"), "USD");

        assertThat(result.highestSeverity()).isEqualTo(Severity.HIGH);
    }

    @Test
    void currencyWithoutThresholds_isNotFlaggedByThisRule() {
        // Left to UnsupportedCurrencyRule - comparing EUR against ZAR thresholds would be wrong
        FraudCheckResult result = evaluate(amount("200000.00"), "EUR");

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

    private BigDecimal amount(String value) {
        return new BigDecimal(value);
    }

    private TransactionEvent sampleEvent(BigDecimal amount, String currency) {
        return new TransactionEvent(
                UUID.randomUUID(),
                UUID.randomUUID(),
                "txn_test",
                Instant.parse("2026-07-14T12:00:00Z"), // midday SAST - avoids OddHourTransactionRule if ever combined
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