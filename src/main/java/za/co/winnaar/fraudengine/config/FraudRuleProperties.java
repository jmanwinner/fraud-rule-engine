package za.co.winnaar.fraudengine.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalTime;
import java.time.ZoneId;

/** Binds per-rule settings under {@code fraud.rules} in application.yml.
 * <p>
 * Each rule has an {@code enabled} flag (default {@code true}). A disabled rule is not
 * registered with the engine at all - see {@link RulesEngineConfig}.
 * */

@Validated
@ConfigurationProperties(prefix = "fraud.rules")
public record FraudRuleProperties(
        @Valid @NotNull HighValue highValue,
        @Valid @NotNull OddHour oddHour,
        @Valid @NotNull Structuring structuring,
        @Valid @NotNull Velocity velocity
) {

    public record HighValue(
            @DefaultValue("true") boolean enabled,
            @NotNull @Positive BigDecimal mediumThreshold,
            @NotNull @Positive BigDecimal highThreshold
    ) {}

    public record OddHour(
            @DefaultValue("true") boolean enabled,
            @NotNull ZoneId zone,
            @NotNull @DateTimeFormat(pattern = "HH:mm") LocalTime windowStart,
            @NotNull @DateTimeFormat(pattern = "HH:mm") LocalTime windowEnd
    ) {}

    public record Structuring(
            @DefaultValue("true") boolean enabled,
            @NotNull @Positive BigDecimal threshold,
            @NotNull @Positive BigDecimal margin
    ) {
        public BigDecimal lowerBound() {
            return threshold.subtract(margin);
        }
    }

    public record Velocity(
            @DefaultValue("true") boolean enabled,
            @Positive int maxTransactions,
            @NotNull Duration window
    ) {}
}
