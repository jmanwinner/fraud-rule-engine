package za.co.winnaar.fraudengine.listener;

import za.co.winnaar.fraudengine.event.TransactionEvent;
import za.co.winnaar.fraudengine.service.FraudEvaluationService;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validation;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Unit tests for TransactionEventListener - what gets skipped and what fails (and so goes to the DLT).
 * Service is mocked, no Kafka needed.
 */

class TransactionEventListenerTest {

    private final FraudEvaluationService fraudEvaluationService = mock(FraudEvaluationService.class);
    private final TransactionEventListener listener = new TransactionEventListener(
            JsonMapper.builder().build(),
            Validation.buildDefaultValidatorFactory().getValidator(),
            fraudEvaluationService);

    @Test
    void brokenJson_failsWithoutEvaluating() {
        assertThatThrownBy(() -> listener.onTransactionEvent(record("{\"eventId\": ")))
                .isInstanceOf(JacksonException.class);

        verifyNoInteractions(fraudEvaluationService);
    }

    @Test
    void invalidEvent_failsWithoutEvaluating() {
        // Valid JSON, but eventId and everything else required is missing
        assertThatThrownBy(() -> listener.onTransactionEvent(record("{\"amount\": 100.00}")))
                .isInstanceOf(ConstraintViolationException.class);

        verifyNoInteractions(fraudEvaluationService);
    }

    @Test
    void duplicateEvent_isSkipped() {
        when(fraudEvaluationService.evaluate(any(TransactionEvent.class)))
                .thenThrow(new DataIntegrityViolationException("duplicate key"));

        assertThatCode(() -> listener.onTransactionEvent(record(validEvent())))
                .doesNotThrowAnyException();
    }

    private ConsumerRecord<String, String> record(String value) {
        return new ConsumerRecord<>("transaction-events", 0, 0L, "key", value);
    }

    private String validEvent() {
        return """
                {
                  "eventId": "e1f1e2a0-9c2d-4e5a-8f11-2f7a6d9c1001",
                  "customerId": "a1c9e8b0-1234-4abc-9def-0987654321ab",
                  "transactionId": "txn_1",
                  "timestamp": "2026-07-16T14:00:00Z",
                  "amount": 100.00,
                  "currency": "ZAR",
                  "category": "GROCERIES",
                  "merchant": { "name": "Shop", "mcc": "5411" },
                  "location": { "country": "ZA", "city": "Cape Town", "latitude": -33.9, "longitude": 18.4 },
                  "paymentMethod": "CARD"
                }
                """;
    }
}
