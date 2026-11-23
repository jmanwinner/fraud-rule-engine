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
 * Thresholds come from fraud.rules.high-value and are in ZAR.
 */
@Rule(name = "HighValueTransactionRule", description = "Flags transactions above a ZAR value threshold")
@RequiredArgsConstructor
public class HighValueTransactionRule implements FraudRule {

    private final FraudRuleProperties.HighValue config;

    @Condition
    public boolean isHighValue(@Fact("transaction") TransactionEvent transaction) {
        return transaction.amount().compareTo(config.mediumThreshold()) >= 0;
    }

    @Action
    public void flag(@Fact("transaction") TransactionEvent transaction,
                      @Fact("fraudResult") FraudCheckResult result) {
        Severity severity = transaction.amount().compareTo(config.highThreshold()) >= 0
                ? Severity.HIGH
                : Severity.MEDIUM;

        result.addFlag(new FraudFlag(
                "HIGH_VALUE_TRANSACTION",
                severity,
                "Transaction amount %s %s exceeds the %s threshold".formatted(
                        transaction.currency(),
                        transaction.amount(),
                        severity == Severity.HIGH ? config.highThreshold() : config.mediumThreshold()
                )
        ));
    }

    @Priority
    public int priority() {
        return 1;
    }
}