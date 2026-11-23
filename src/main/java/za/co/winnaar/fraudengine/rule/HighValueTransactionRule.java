package za.co.winnaar.fraudengine.rule;

import lombok.RequiredArgsConstructor;
import org.jeasy.rules.annotation.Action;
import org.jeasy.rules.annotation.Condition;
import org.jeasy.rules.annotation.Fact;
import org.jeasy.rules.annotation.Priority;
import org.jeasy.rules.annotation.Rule;
import za.co.winnaar.fraudengine.config.FraudRuleProperties;
import za.co.winnaar.fraudengine.model.FraudCheckResult;
import za.co.winnaar.fraudengine.model.FraudFlag;
import za.co.winnaar.fraudengine.model.Severity;
import za.co.winnaar.fraudengine.event.TransactionEvent;

/**
 * Flags transactions whose amount exceeds a threshold, tiered by severity.
 * Thresholds come from fraud.rules.high-value, per currency.
 * Doesn't fire for a currency without thresholds - UnsupportedCurrencyRule flags those.
 */
@Rule(name = "HighValueTransactionRule", description = "Flags transactions above a value threshold for their currency")
@RequiredArgsConstructor
public class HighValueTransactionRule implements FraudRule {

    private final FraudRuleProperties.HighValue config;

    @Condition
    public boolean isHighValue(@Fact("transaction") TransactionEvent transaction) {
        FraudRuleProperties.HighValue.Tiers tiers = config.thresholds().get(transaction.currency());
        return tiers != null && transaction.amount().compareTo(tiers.mediumThreshold()) >= 0;
    }

    @Action
    public void flag(@Fact("transaction") TransactionEvent transaction,
                      @Fact("fraudResult") FraudCheckResult result) {
        FraudRuleProperties.HighValue.Tiers tiers = config.thresholds().get(transaction.currency());
        Severity severity = transaction.amount().compareTo(tiers.highThreshold()) >= 0
                ? Severity.HIGH
                : Severity.MEDIUM;

        result.addFlag(new FraudFlag(
                "HIGH_VALUE_TRANSACTION",
                severity,
                "Transaction amount %s %s exceeds the %s threshold".formatted(
                        transaction.currency(),
                        transaction.amount(),
                        severity == Severity.HIGH ? tiers.highThreshold() : tiers.mediumThreshold()
                )
        ));
    }

    @Priority
    public int priority() {
        return 1;
    }
}