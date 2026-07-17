package za.co.winnaar.fraudengine.model;

public record FraudFlag(
        String ruleName,
        Severity severity,
        String reason
) {}