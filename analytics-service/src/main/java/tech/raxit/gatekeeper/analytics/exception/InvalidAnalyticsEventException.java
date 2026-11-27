package tech.raxit.gatekeeper.analytics.exception;

public class InvalidAnalyticsEventException extends RuntimeException {

    public InvalidAnalyticsEventException(String message) {
        super(message);
    }

    public InvalidAnalyticsEventException(
            String message,
            Throwable cause
    ) {
        super(message, cause);
    }
}