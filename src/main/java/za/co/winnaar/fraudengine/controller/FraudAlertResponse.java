package za.co.winnaar.fraudengine.controller;

import za.co.winnaar.fraudengine.model.FraudFlag;
import za.co.winnaar.fraudengine.model.Severity;
import za.co.winnaar.fraudengine.model.FraudAlert;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record FraudAlertResponse(
        UUID id,
        UUID eventId,
        String transactionId,
        UUID customerId,
        BigDecimal amount,
        String currency,
        Severity highestSeverity,
        List<FraudFlag> flags,
        Instant createdAt
) {
    public static FraudAlertResponse from(FraudAlert alert) {
        return new FraudAlertResponse(
                alert.getId(),
                alert.getEventId(),
                alert.getTransactionId(),
                alert.getCustomerId(),
                alert.getAmount(),
                alert.getCurrency(),
                alert.getHighestSeverity(),
                alert.getFlags(),
                alert.getCreatedAt()
        );
    }
}