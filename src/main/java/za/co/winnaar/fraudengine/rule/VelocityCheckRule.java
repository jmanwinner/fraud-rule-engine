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

/**
 * Flags customers exceeding the fraud.rules.velocity threshold (default more than 5 in 10 minutes).
 */


@Rule(name = "VelocityCheckRule", description = "Flags customers exceeding transaction velocity threshold")
@RequiredArgsConstructor
public class VelocityCheckRule implements FraudRule {

    private final FraudRuleProperties.Velocity config;

    @Condition
    public boolean isHighVelocity(@Fact("recentTransactionCount") Long recentTransactionCount) {
        return recentTransactionCount != null && recentTransactionCount > config.maxTransactions();
    }

    @Action
    public void flag(@Fact("transaction") TransactionEvent transaction,
                      @Fact("recentTransactionCount") Long recentTransactionCount,
                      @Fact("fraudResult") FraudCheckResult result) {
        result.addFlag(new FraudFlag(
                "VELOCITY_CHECK",
                Severity.HIGH,
                "Customer had %d transactions in the last %d minutes, exceeding the threshold of %d"
                        .formatted(recentTransactionCount, config.window().toMinutes(), config.maxTransactions())
        ));
    }

    @Priority
    public int priority() {
        return 1;
    }
}