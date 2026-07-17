package za.co.winnaar.fraudengine.exception;

import java.util.UUID;

public class FraudAlertNotFoundException extends RuntimeException {

    public FraudAlertNotFoundException(UUID eventId) {
        super("No fraud alert found for eventId: " + eventId);
    }
}