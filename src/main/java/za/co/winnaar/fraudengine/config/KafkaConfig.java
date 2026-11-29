package za.co.winnaar.fraudengine.config;

import jakarta.validation.ConstraintViolationException;
import lombok.RequiredArgsConstructor;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.common.TopicPartition;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.FixedBackOff;
import tools.jackson.core.JacksonException;

/**
 * Topics for the Kafka input, and what happens when a message can't be processed:
 * retry a few times, then park it on the dead letter topic. Values come from fraud.kafka in application.yml.
 */

@Configuration
@EnableConfigurationProperties(FraudKafkaProperties.class)
@RequiredArgsConstructor
public class KafkaConfig {

    private final FraudKafkaProperties properties;

    // Producers key messages by customerId - Kafka hashes the key to pick the partition,
    // so a customer's events stay on one partition and are processed in order
    @Bean
    public NewTopic transactionEventsTopic() {
        return TopicBuilder.name(properties.topic())
                .partitions(properties.partitions()).replicas(properties.replicas()).build();
    }

    // Same partition count - failed messages are published to the same partition number on the DLT
    @Bean
    public NewTopic transactionEventsDeadLetterTopic() {
        return TopicBuilder.name(properties.deadLetterTopic())
                .partitions(properties.partitions()).replicas(properties.replicas()).build();
    }

    @Bean
    public DefaultErrorHandler kafkaErrorHandler(KafkaTemplate<String, String> kafkaTemplate) {
        // Publish to our DLT explicitly, same partition as the failed record - the library default name
        // isn't the topic we create, and a default can change between versions
        DeadLetterPublishingRecoverer recoverer = new DeadLetterPublishingRecoverer(kafkaTemplate,
                (record, ex) -> new TopicPartition(properties.deadLetterTopic(), record.partition()));

        DefaultErrorHandler errorHandler = new DefaultErrorHandler(
                recoverer,
                new FixedBackOff(properties.retry().interval().toMillis(), properties.retry().maxAttempts()));

        // Bad JSON or a failed validation won't fix itself - straight to the DLT, no retries
        errorHandler.addNotRetryableExceptions(JacksonException.class, ConstraintViolationException.class);
        return errorHandler;
    }
}
