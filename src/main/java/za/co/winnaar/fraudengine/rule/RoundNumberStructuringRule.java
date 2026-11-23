package za.co.winnaar.fraudengine.rule;

import za.co.winnaar.fraudengine.config.FraudRuleProperties;
import za.co.winnaar.fraudengine.event.TransactionEvent;
import za.co.winnaar.fraudengine.model.FraudCheckResult;
import za.co.winnaar.fraudengine.model.FraudFlag;
import za.co.winnaar.fraudengine.model.Severity;
import lombok.RequiredArgsConstructor;
import org.jeasy.rules.annotation.Action;
import org.jeasy.rules.annotation.Condition;
import org.jeasy.rules.annotation.Fact;
import org.jeasy.rules.annotation.Priority;
import org.jeasy.rules.annotation.Rule;

import java.math.BigDecimal;

/**
 * Flags transactions just under the fraud.rules.structuring threshold (default R24,999.99),
 * Self‑contained: checks only the event amount and currency.
 * Only applies to currencies with a configured threshold.
 */

@Rule(name = "RoundNumberStructuringRule", description = "Flags amounts just under the reporting threshold")
@RequiredArgsConstructor
public class RoundNumberStructuringRule implements FraudRule {

    private final FraudRuleProperties.Structuring config;

    @Condition
    public boolean isNearStructuringThreshold(@Fact("transaction") TransactionEvent transaction) {
        FraudRuleProperties.Structuring.Band band = config.thresholds().get(transaction.currency());
        BigDecimal amount = transaction.amount();
        return band != null
                && amount.compareTo(band.lowerBound()) >= 0 && amount.compareTo(band.threshold()) <= 0;
    }

    @Action
    public void flag(@Fact("transaction") TransactionEvent transaction,
                      @Fact("fraudResult") FraudCheckResult result) {
        FraudRuleProperties.Structuring.Band band = config.thresholds().get(transaction.currency());
        result.addFlag(new FraudFlag(
                "ROUND_NUMBER_STRUCTURING",
                Severity.MEDIUM,
                "Transaction amount %s %s falls just under the reporting threshold of %s %s"
                        .formatted(transaction.currency(), transaction.amount(),
                                transaction.currency(), band.threshold())
        ));
    }

    @Priority
    public int priority() {
        return 2;
    }
}