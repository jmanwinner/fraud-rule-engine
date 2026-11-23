package za.co.winnaar.fraudengine.rule;

import lombok.RequiredArgsConstructor;
import org.jeasy.rules.annotation.Action;
import org.jeasy.rules.annotation.Condition;
import org.jeasy.rules.annotation.Fact;
import org.jeasy.rules.annotation.Priority;
import org.jeasy.rules.annotation.Rule;
import za.co.winnaar.fraudengine.config.FraudRuleProperties;
import za.co.winnaar.fraudengine.event.TransactionEvent;
import za.co.winnaar.fraudengine.model.FraudCheckResult;
import za.co.winnaar.fraudengine.model.FraudFlag;
import za.co.winnaar.fraudengine.model.Severity;

/**
 * Flags transactions in a currency that has no high-value thresholds configured.
 * The amount rules can't judge these, so rather flag it than let it through as clean.
 */

@Rule(name = "UnsupportedCurrencyRule", description = "Flags transactions in a currency with no configured thresholds")
@RequiredArgsConstructor
public class UnsupportedCurrencyRule implements FraudRule {

    private final FraudRuleProperties.HighValue highValueConfig;

    @Condition
    public boolean isUnsupportedCurrency(@Fact("transaction") TransactionEvent transaction) {
        return !highValueConfig.thresholds().containsKey(transaction.currency());
    }

    @Action
    public void flag(@Fact("transaction") TransactionEvent transaction,
                      @Fact("fraudResult") FraudCheckResult result) {
        result.addFlag(new FraudFlag(
                "UNSUPPORTED_CURRENCY",
                Severity.LOW,
                "No fraud thresholds configured for currency %s, amount rules were not applied"
                        .formatted(transaction.currency())
        ));
    }

    @Priority
    public int priority() {
        return 3;
    }
}
