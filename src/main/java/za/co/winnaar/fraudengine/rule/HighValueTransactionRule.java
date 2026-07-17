package za.co.winnaar.fraudengine.rule;

import org.jeasy.rules.annotation.Action;
import org.jeasy.rules.annotation.Condition;
import org.jeasy.rules.annotation.Fact;
import org.jeasy.rules.annotation.Priority;
import org.jeasy.rules.annotation.Rule;
import za.co.winnaar.fraudengine.model.FraudCheckResult;
import za.co.winnaar.fraudengine.model.FraudFlag;
import za.co.winnaar.fraudengine.model.Severity;
import za.co.winnaar.fraudengine.event.TransactionEvent;

import java.math.BigDecimal;

/**
 * Flags transactions whose amount exceeds a threshold, tiered by severity.
 * Thresholds are in ZAR.
 */
@Rule(name = "HighValueTransactionRule", description = "Flags transactions above a ZAR value threshold")
public class HighValueTransactionRule {

    public static final BigDecimal HIGH_THRESHOLD = new BigDecimal("150000.00");
    public static final BigDecimal MEDIUM_THRESHOLD = new BigDecimal("50000.00");

    @Condition
    public boolean isHighValue(@Fact("transaction") TransactionEvent transaction) {
        return transaction.amount().compareTo(MEDIUM_THRESHOLD) >= 0;
    }

    @Action
    public void flag(@Fact("transaction") TransactionEvent transaction,
                      @Fact("fraudResult") FraudCheckResult result) {
        Severity severity = transaction.amount().compareTo(HIGH_THRESHOLD) >= 0
                ? Severity.HIGH
                : Severity.MEDIUM;

        result.addFlag(new FraudFlag(
                "HIGH_VALUE_TRANSACTION",
                severity,
                "Transaction amount %s %s exceeds the %s threshold".formatted(
                        transaction.currency(),
                        transaction.amount(),
                        severity == Severity.HIGH ? HIGH_THRESHOLD : MEDIUM_THRESHOLD
                )
        ));
    }

    @Priority
    public int priority() {
        return 1;
    }
}