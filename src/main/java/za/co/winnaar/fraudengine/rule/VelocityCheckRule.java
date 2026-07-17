package za.co.winnaar.fraudengine.rule;

import za.co.winnaar.fraudengine.event.TransactionEvent;
import za.co.winnaar.fraudengine.model.FraudCheckResult;
import za.co.winnaar.fraudengine.model.FraudFlag;
import za.co.winnaar.fraudengine.model.Severity;
import org.jeasy.rules.annotation.Action;
import org.jeasy.rules.annotation.Condition;
import org.jeasy.rules.annotation.Fact;
import org.jeasy.rules.annotation.Priority;
import org.jeasy.rules.annotation.Rule;

/**
 * Flags customers exceeding the transaction velocity threshold (more than 5 in 10 minutes).
 */


@Rule(name = "VelocityCheckRule", description = "Flags customers exceeding transaction velocity threshold")
public class VelocityCheckRule {

    public static final long VELOCITY_THRESHOLD = 5;

    @Condition
    public boolean isHighVelocity(@Fact("recentTransactionCount") Long recentTransactionCount) {
        return recentTransactionCount != null && recentTransactionCount > VELOCITY_THRESHOLD;
    }

    @Action
    public void flag(@Fact("transaction") TransactionEvent transaction,
                      @Fact("recentTransactionCount") Long recentTransactionCount,
                      @Fact("fraudResult") FraudCheckResult result) {
        result.addFlag(new FraudFlag(
                "VELOCITY_CHECK",
                Severity.HIGH,
                "Customer had %d transactions in the last 10 minutes, exceeding the threshold of %d"
                        .formatted(recentTransactionCount, VELOCITY_THRESHOLD)
        ));
    }

    @Priority
    public int priority() {
        return 1;
    }
}