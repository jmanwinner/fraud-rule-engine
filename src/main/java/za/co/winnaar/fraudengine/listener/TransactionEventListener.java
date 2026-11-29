package za.co.winnaar.fraudengine.listener;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;
import za.co.winnaar.fraudengine.event.TransactionEvent;
import za.co.winnaar.fraudengine.service.FraudEvaluationService;

import java.util.Set;

/**
 * Kafka input - same evaluation as the REST endpoint, events just arrive on a topic.
 * Uses the app's JsonMapper and the same validation rules as the controller.
 */

@Slf4j
@Component
@RequiredArgsConstructor
public class TransactionEventListener {

    private final JsonMapper jsonMapper;
    private final Validator validator;
    private final FraudEvaluationService fraudEvaluationService;

    @KafkaListener(topics = "${fraud.kafka.topic}")
    public void onTransactionEvent(ConsumerRecord<String, String> record) {
        TransactionEvent event = jsonMapper.readValue(record.value(), TransactionEvent.class);

        Set<ConstraintViolation<TransactionEvent>> violations = validator.validate(event);
        if (!violations.isEmpty()) {
            throw new ConstraintViolationException(violations);
        }

        try {
            fraudEvaluationService.evaluate(event);
        } catch (DataIntegrityViolationException ex) {
            // Kafka is at-least-once, so the same event can arrive twice - already processed, skip it
            log.info("Event {} already processed, skipping", event.eventId());
        }
    }
}
