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

import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;

/**
 * Flags transactions between 02:00–05:00 SAST,
 * Self‑contained: relies only on the event’s timestamp.
 */

@Rule(name = "OddHourTransactionRule", description = "Flags transactions occurring during unusual hours (SAST)")
public class OddHourTransactionRule {

    private static final ZoneId SAST = ZoneId.of("Africa/Johannesburg");
    private static final LocalTime WINDOW_START = LocalTime.of(2, 0);
    private static final LocalTime WINDOW_END = LocalTime.of(5, 0);

    @Condition
    public boolean isOddHour(@Fact("transaction") TransactionEvent transaction) {
        LocalTime localTime = ZonedDateTime.ofInstant(transaction.timestamp(), SAST).toLocalTime();
        return !localTime.isBefore(WINDOW_START) && localTime.isBefore(WINDOW_END);
    }

    @Action
    public void flag(@Fact("transaction") TransactionEvent transaction,
                      @Fact("fraudResult") FraudCheckResult result) {
        LocalTime localTime = ZonedDateTime.ofInstant(transaction.timestamp(), SAST).toLocalTime();
        result.addFlag(new FraudFlag(
                "ODD_HOUR_TRANSACTION",
                Severity.LOW,
                "Transaction occurred at %s SAST, within the unusual-hours window (%s-%s)"
                        .formatted(localTime, WINDOW_START, WINDOW_END)
        ));
    }

    @Priority
    public int priority() {
        return 3;
    }
}