package za.co.winnaar.fraudengine.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jeasy.rules.api.Facts;
import org.jeasy.rules.api.Rules;
import org.jeasy.rules.api.RulesEngine;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import za.co.winnaar.fraudengine.config.FraudRuleProperties;
import za.co.winnaar.fraudengine.model.FraudCheckResult;
import za.co.winnaar.fraudengine.event.TransactionEvent;
import za.co.winnaar.fraudengine.model.FraudAlert;
import za.co.winnaar.fraudengine.repository.FraudAlertRepository;
import za.co.winnaar.fraudengine.model.TransactionEventRecord;
import za.co.winnaar.fraudengine.repository.TransactionEventRepository;
import za.co.winnaar.fraudengine.exception.FraudAlertNotFoundException;

import java.util.UUID;

/**
 * Coordinates fraud rule evaluation for incoming transactions.
 * Each event is persisted for historical context, then evaluated
 * against the Easy Rules engine. Matching rules append FraudFlags
 * to a shared FraudCheckResult, which may be persisted as an alert.
 */

@Slf4j
@Service
@RequiredArgsConstructor
public class FraudEvaluationService {

    private final FraudAlertRepository fraudAlertRepository;
    private final TransactionEventRepository transactionEventRepository;
    private final RulesEngine rulesEngine;
    private final Rules fraudRules;
    private final FraudRuleProperties ruleProperties;
    private final VelocityCounter velocityCounter;

    // Event and alert are saved together or not at all - otherwise a failed alert save leaves the
    // event behind, and the client's retry gets rejected as a duplicate with no alert ever stored
    @Transactional
    public FraudCheckResult evaluate(TransactionEvent event) {
        long startedAt = System.nanoTime();
        log.info("Evaluating transaction event {} for customer {}", event.eventId(), event.customerId());

        recordRawEvent(event);

        FraudCheckResult result = new FraudCheckResult(event.eventId(), event.transactionId());

        Facts facts = new Facts();
        facts.put("transaction", event);
        facts.put("fraudResult", result);
        // Only hit Redis/the DB for the count when the velocity rule is switched on
        if (ruleProperties.velocity().enabled()) {
            facts.put("recentTransactionCount",
                    velocityCounter.recordAndCount(event, ruleProperties.velocity().window()));
        }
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
        // Flush now so a duplicate eventId fails here (409) and not only at commit, after the rules ran
        transactionEventRepository.saveAndFlush(record);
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
        log.info("Retrieving fraud alert for event {}", eventId);
        return fraudAlertRepository.findByEventId(eventId)
                .orElseThrow(() -> new FraudAlertNotFoundException(eventId));
    }

    public Page<FraudAlert> getByCustomerId(UUID customerId, Pageable pageable) {
        log.info("Retrieving fraud alerts for customer {} (page {}, size {})",
                customerId, pageable.getPageNumber(), pageable.getPageSize());
        return fraudAlertRepository.findByCustomerId(customerId, pageable);
    }
}