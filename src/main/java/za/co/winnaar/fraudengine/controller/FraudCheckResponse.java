package za.co.winnaar.fraudengine.controller;

import za.co.winnaar.fraudengine.model.FraudCheckResult;
import za.co.winnaar.fraudengine.model.FraudFlag;
import za.co.winnaar.fraudengine.model.Severity;

import java.util.List;
import java.util.UUID;

public record FraudCheckResponse(
        UUID eventId,
        String transactionId,
        boolean flagged,
        Severity highestSeverity,
        List<FraudFlag> flags
) {
    public static FraudCheckResponse from(FraudCheckResult result) {
        return new FraudCheckResponse(
                result.getEventId(),
                result.getTransactionId(),
                result.isFlagged(),
                result.highestSeverity(),
                result.getFlags()
        );
    }
}