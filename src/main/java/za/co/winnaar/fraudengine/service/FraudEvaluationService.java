package za.co.winnaar.fraudengine.service;

import org.jeasy.rules.api.Facts;
import org.jeasy.rules.api.Rules;
import org.jeasy.rules.api.RulesEngine;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import za.co.winnaar.fraudengine.model.FraudCheckResult;
import za.co.winnaar.fraudengine.event.TransactionEvent;
import za.co.winnaar.fraudengine.model.FraudAlert;
import za.co.winnaar.fraudengine.repository.FraudAlertRepository;
import za.co.winnaar.fraudengine.model.TransactionEventRecord;
import za.co.winnaar.fraudengine.repository.TransactionEventRepository;
import za.co.winnaar.fraudengine.exception.FraudAlertNotFoundException;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

/**
 * Coordinates fraud rule evaluation for incoming transactions.
 * Each event is persisted for historical context, then evaluated
 * against the Easy Rules engine. Matching rules append FraudFlags
 * to a shared FraudCheckResult, which may be persisted as an alert.
 */

@Service
public class FraudEvaluationService {

    private static final Logger log = LoggerFactory.getLogger(FraudEvaluationService.class);

    private static final Duration VELOCITY_WINDOW = Duration.ofMinutes(10);

    private final FraudAlertRepository fraudAlertRepository;
    private final TransactionEventRepository transactionEventRepository;
    private final RulesEngine rulesEngine;
    private final Rules fraudRules;

    public FraudEvaluationService(FraudAlertRepository fraudAlertRepository,
                                   TransactionEventRepository transactionEventRepository,
                                   RulesEngine rulesEngine,
                                   Rules fraudRules) {
        this.fraudAlertRepository = fraudAlertRepository;
        this.transactionEventRepository = transactionEventRepository;
        this.rulesEngine = rulesEngine;
        this.fraudRules = fraudRules;
    }

    public FraudCheckResult evaluate(TransactionEvent event) {
        long startedAt = System.nanoTime();
        log.info("Evaluating transaction event {} for customer {}", event.eventId(), event.customerId());

        recordRawEvent(event);

        FraudCheckResult result = new FraudCheckResult(event.eventId(), event.transactionId());

        Facts facts = new Facts();
        facts.put("transaction", event);
        facts.put("fraudResult", result);
        facts.put("recentTransactionCount", countRecentTransactions(event));

        rulesEngine.fire(fraudRules, facts);

        if (result.isFlagged()) {
            log.info("Event {} flagged with {} rule(s):\n{}",
                    event.eventId(), result.getFlags().size(), formatFlags(result));
            persist(event, result);
        }

        long totalElapsedMs = (System.nanoTime() - startedAt) / 1_000_000;
        log.info("Evaluation completed for event {} (total: {}ms)", event.eventId(), totalElapsedMs);

        return result;
    }

    private String formatFlags(FraudCheckResult result) {
        StringBuilder sb = new StringBuilder();
        for (var flag : result.getFlags()) {
            sb.append("  - [%s] %s: %s%n".formatted(flag.severity(), flag.ruleName(), flag.reason()));
        }
        return sb.toString().stripTrailing();
    }

    private void recordRawEvent(TransactionEvent event) {
        TransactionEventRecord record = new TransactionEventRecord(
                event.eventId(),
                event.customerId(),
                event.transactionId(),
                event.amount(),
                event.currency(),
                event.timestamp()
        );
        transactionEventRepository.save(record);
    }

    private long countRecentTransactions(TransactionEvent event) {
        Instant windowStart = event.timestamp().minus(VELOCITY_WINDOW);
        return transactionEventRepository.countByCustomerIdAndOccurredAtGreaterThanEqual(
                event.customerId(), windowStart);
    }

    private void persist(TransactionEvent event, FraudCheckResult result) {
        FraudAlert alert = new FraudAlert(
                event.eventId(),
                event.transactionId(),
                event.customerId(),
                event.amount(),
                event.currency(),
                result.highestSeverity(),
                result.getFlags()
        );
        fraudAlertRepository.save(alert);
        log.info("Persisted fraud alert for event {}", event.eventId());
    }

    public FraudAlert getByEventId(UUID eventId) {
        return fraudAlertRepository.findByEventId(eventId)
                .orElseThrow(() -> new FraudAlertNotFoundException(eventId));
    }

    public Page<FraudAlert> getByCustomerId(UUID customerId, Pageable pageable) {
        return fraudAlertRepository.findByCustomerId(customerId, pageable);
    }
}