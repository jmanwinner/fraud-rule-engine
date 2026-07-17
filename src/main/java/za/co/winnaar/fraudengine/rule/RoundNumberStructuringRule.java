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

import java.math.BigDecimal;

/**
 * Flags transactions just under threshold (R24,999.99),
 * Self‑contained: checks only the event amount.
 */

@Rule(name = "RoundNumberStructuringRule", description = "Flags amounts just under the reporting threshold")
public class RoundNumberStructuringRule {

    public static final BigDecimal STRUCTURING_THRESHOLD = new BigDecimal("24999.99");

    // Amounts within this margin below the threshold are considered suspicious -
    // wide enough to catch "just under" behaviour without flagging every
    // mid-range transaction.
    public static final BigDecimal STRUCTURING_MARGIN = new BigDecimal("3000.00");

    private static final BigDecimal LOWER_BOUND = STRUCTURING_THRESHOLD.subtract(STRUCTURING_MARGIN);

    @Condition
    public boolean isNearStructuringThreshold(@Fact("transaction") TransactionEvent transaction) {
        BigDecimal amount = transaction.amount();
        return amount.compareTo(LOWER_BOUND) >= 0 && amount.compareTo(STRUCTURING_THRESHOLD) <= 0;
    }

    @Action
    public void flag(@Fact("transaction") TransactionEvent transaction,
                      @Fact("fraudResult") FraudCheckResult result) {
        result.addFlag(new FraudFlag(
                "ROUND_NUMBER_STRUCTURING",
                Severity.MEDIUM,
                "Transaction amount %s %s falls just under the reporting threshold of %s %s"
                        .formatted(transaction.currency(), transaction.amount(),
                                transaction.currency(), STRUCTURING_THRESHOLD)
        ));
    }

    @Priority
    public int priority() {
        return 2;
    }
}