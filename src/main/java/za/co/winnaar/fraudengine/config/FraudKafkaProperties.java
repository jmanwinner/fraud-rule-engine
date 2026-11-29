package za.co.winnaar.fraudengine.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;

/**
 * Binds the Kafka input settings under {@code fraud.kafka} in application.yml.
 * Partitions and replicas differ per environment, e.g. 1 replica locally, 3 in production.
 */

@Validated
@ConfigurationProperties(prefix = "fraud.kafka")
public record FraudKafkaProperties(
        @NotBlank String topic,
        @Positive int partitions,
        @Positive int replicas,
        @Valid @NotNull Retry retry
) {

    // Derived from the topic so it can't drift - KafkaConfig points the recoverer at it
    public String deadLetterTopic() {
        return topic + ".DLT";
    }

    public record Retry(
            @NotNull Duration interval,
            @PositiveOrZero int maxAttempts
    ) {}
}
