package tech.raxit.gatekeeper.analytics.validator;

import org.springframework.stereotype.Component;
import tech.raxit.gatekeeper.analytics.exception.InvalidAnalyticsEventException;
import tech.raxit.gatekeeper.contracts.analytics.GatewayAnalyticsEvent;
import tech.raxit.gatekeeper.contracts.analytics.GatewayTimings;

@Component
public class GatewayAnalyticsValidator {

    public void validate(GatewayAnalyticsEvent event) {
        require(event != null, "Analytics event must not be null");

        require(event.eventId() != null, "Event ID is required");

        require(event.schemaVersion() == GatewayAnalyticsEvent.CURRENT_SCHEMA_VERSION, "Unsupported analytics schema version");

        requireText(event.correlationId(), "Correlation ID");

        requireText(event.gatewayInstanceId(), "Gateway instance ID");

        require(event.timestamp() != null, "Event timestamp is required");

        require(event.completedAt() != null, "Completion timestamp is required");

        requireText(event.httpMethod(), "HTTP method");

        requireText(event.protocol(), "HTTP protocol");

        validateStatusCode(event.statusCode(), "HTTP status code");

        if (event.upstreamStatusCode() != null) {
            validateStatusCode(event.upstreamStatusCode(), "Upstream status code");
        }

        require(event.authenticationOutcome() != null, "Authentication outcome is required");

        require(event.outcome() != null, "Gateway outcome is required");

        validateNonNegative(event.requestSizeBytes(), "Request size");

        validateNonNegative(event.responseSizeBytes(), "Response size");

        validateNonNegative(event.rateLimitLimit(), "Rate limit");

        validateNonNegative(event.rateLimitRemaining(), "Rate limit remaining");

        validateOrganization(event);

        validateRoute(event);

        validateForwarding(event);

        validateRateLimit(event);

        validateIdempotency(event);

        validateTimings(event.timings());
    }

    private void validateOrganization(GatewayAnalyticsEvent event) {
        if (event.organizationId() != null) {
            require(
                    event.organizationId() > 0,
                    "Organization ID must be positive"
            );
        }
    }

    private void validateRoute(GatewayAnalyticsEvent event) {

        if (event.routeDatabaseId() == null) {
            return;
        }

        require(event.routeDatabaseId() > 0, "Route database ID must be positive");

        require(event.organizationId() != null, "Organization ID is required for a matched route");

        requireText(event.routeId(), "Route ID");

        requireText(event.routePattern(), "Route pattern");
    }

    private void validateForwarding(GatewayAnalyticsEvent event) {
        if (event.upstreamResponseReceived()) {
            require(event.forwardingAttempted(), "Upstream response requires forwarding attempt");

            require(event.upstreamStatusCode() != null, "Upstream response requires upstream status");
        }

        if (event.upstreamStatusCode() != null) {
            require(event.upstreamResponseReceived(), "Upstream status requires upstream response");
        }
    }

    private void validateRateLimit(GatewayAnalyticsEvent event) {
        if (event.rateLimitLimit() != null && event.rateLimitRemaining() != null) {
            require(event.rateLimitRemaining() <= event.rateLimitLimit(), "Remaining rate limit exceeds configured limit");
        }
    }

    private void validateIdempotency(GatewayAnalyticsEvent event) {
        if (!event.idempotencyReplay()) {
            return;
        }

        require(Boolean.TRUE.equals(event.idempotencyEnabled()), "Replay requires idempotency to be enabled");

        require(!event.forwardingAttempted(), "Replayed request must not be forwarded");

        require(!event.upstreamResponseReceived(), "Replayed request must not receive upstream response");
    }

    private void validateTimings(GatewayTimings timings) {
        require(timings != null, "Gateway timings are required");

        long total = timings.totalDurationNanos();

        require(total >= 0, "Total duration must not be negative");

        validateDuration(timings.gatewayDurationNanos(), total, "Gateway duration");

        validateDuration(timings.authenticationDurationNanos(), total, "Authentication duration");

        validateDuration(timings.authorizationDurationNanos(), total, "Authorization duration");

        validateDuration(timings.routeMatchingDurationNanos(), total, "Route matching duration");

        validateDuration(timings.methodValidationDurationNanos(), total, "Method validation duration");

        validateDuration(timings.rateLimitDurationNanos(), total, "Rate limit duration");

        validateDuration(timings.requestBodyReadDurationNanos(), total, "Request body read duration");

        validateDuration(timings.targetResolutionDurationNanos(), total, "Target resolution duration");

        validateDuration(timings.requestHeaderTransformationDurationNanos(), total, "Request header transformation duration");

        validateDuration(timings.idempotencyLookupDurationNanos(), total, "Idempotency lookup duration");

        validateDuration(timings.upstreamDurationNanos(), total, "Upstream duration");

        validateDuration(timings.idempotencyCompletionDurationNanos(), total, "Idempotency completion duration");

        validateDuration(timings.responseHeaderTransformationDurationNanos(), total, "Response header transformation duration");
    }

    private void validateDuration(Long duration, long totalDuration, String fieldName) {
        if (duration == null) {
            return;
        }

        require(duration >= 0, fieldName + " must not be negative");

        require(duration <= totalDuration, fieldName + " exceeds total request duration");
    }

    private void validateNonNegative(Long value, String fieldName) {
        if (value == null) {
            return;
        }

        require(value >= 0, fieldName + " must not be negative");
    }

    private void validateStatusCode(int statusCode, String fieldName) {
        require(statusCode >= 100 && statusCode <= 599, fieldName + " is invalid");
    }

    private void requireText(String value, String fieldName) {
        require(value != null && !value.isBlank(), fieldName + " is required");
    }

    private void require(boolean condition, String message) {
        if (!condition) {
            throw new InvalidAnalyticsEventException(message);
        }
    }
}