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
 * Unit tests for UnsupportedCurrencyRule.
 * Supported currencies: ZAR, USD.
 */

class UnsupportedCurrencyRuleTest {

    private final RulesEngine rulesEngine = new DefaultRulesEngine();
    private final Rules rules = new Rules(new UnsupportedCurrencyRule(
            new FraudRuleProperties.HighValue(true, Map.of(
                    "ZAR", new Tiers(new BigDecimal("50000.00"), new BigDecimal("150000.00")),
                    "USD", new Tiers(new BigDecimal("2800.00"), new BigDecimal("8500.00"))))));

    @Test
    void supportedCurrency_isNotFlagged() {
        assertThat(evaluate("ZAR").isFlagged()).isFalse();
        assertThat(evaluate("USD").isFlagged()).isFalse();
    }

    @Test
    void unsupportedCurrency_isFlaggedLow() {
        FraudCheckResult result = evaluate("EUR");

        assertThat(result.isFlagged()).isTrue();
        assertThat(result.highestSeverity()).isEqualTo(Severity.LOW);
        assertThat(result.getFlags().get(0).ruleName()).isEqualTo("UNSUPPORTED_CURRENCY");
    }

    private FraudCheckResult evaluate(String currency) {
        TransactionEvent event = sampleEvent(currency);
        FraudCheckResult result = new FraudCheckResult(event.eventId(), event.transactionId());

        Facts facts = new Facts();
        facts.put("transaction", event);
        facts.put("fraudResult", result);

        rulesEngine.fire(rules, facts);
        return result;
    }

    private TransactionEvent sampleEvent(String currency) {
        return new TransactionEvent(
                UUID.randomUUID(),
                UUID.randomUUID(),
                "txn_test",
                Instant.parse("2026-07-14T12:00:00Z"),
                new BigDecimal("500.00"),
                currency,
                "TRAVEL",
                new TransactionEvent.Merchant("Test Merchant", "4722"),
                new TransactionEvent.Location("DE", "Berlin", 52.5200, 13.4050),
                "CARD",
                "4242"
        );
    }
}
