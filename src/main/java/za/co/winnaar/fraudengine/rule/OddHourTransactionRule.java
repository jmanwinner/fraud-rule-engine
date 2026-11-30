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

import java.time.LocalTime;
import java.time.ZonedDateTime;

/**
 * Flags transactions inside the fraud.rules.odd-hour window (default 02:00-05:00 SAST),
 * Self‑contained: relies only on the event’s timestamp.
 */

@Rule(name = "OddHourTransactionRule", description = "Flags transactions occurring during unusual hours (SAST)")
@RequiredArgsConstructor
public class OddHourTransactionRule implements FraudRule {

    private final FraudRuleProperties.OddHour config;

    @Condition
    public boolean isOddHour(@Fact("transaction") TransactionEvent transaction) {
        LocalTime localTime = ZonedDateTime.ofInstant(transaction.timestamp(), config.zone()).toLocalTime();
        return !localTime.isBefore(config.windowStart()) && localTime.isBefore(config.windowEnd());
    }

    @Action
    public void flag(@Fact("transaction") TransactionEvent transaction,
                      @Fact("fraudResult") FraudCheckResult result) {
        LocalTime localTime = ZonedDateTime.ofInstant(transaction.timestamp(), config.zone()).toLocalTime();
        result.addFlag(new FraudFlag(
                "ODD_HOUR_TRANSACTION",
                Severity.LOW,
                "Transaction occurred at %s %s, within the unusual-hours window (%s-%s)"
                        .formatted(localTime, config.zone(), config.windowStart(), config.windowEnd())
        ));
    }

    @Priority
    public int priority() {
        return 3;
    }
}