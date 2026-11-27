package tech.raxit.gatekeeper.contracts.analytics;

public enum GatewayOutcome {

    // Successful processing
    SUCCESS,
    IDEMPOTENCY_REPLAY,

    // Routing
    ROUTE_NOT_FOUND,
    METHOD_NOT_ALLOWED,

    // Security
    AUTHENTICATION_REQUIRED,
    AUTHENTICATION_FAILED,
    ACCESS_DENIED,

    // Rate limiting
    RATE_LIMITED,
    RATE_LIMIT_UNAVAILABLE,

    // Idempotency
    IDEMPOTENCY_KEY_INVALID,
    IDEMPOTENCY_CONFLICT,
    IDEMPOTENCY_IN_PROGRESS,
    IDEMPOTENCY_UNAVAILABLE,

    // Request processing
    REQUEST_TOO_LARGE,
    REQUEST_READ_ERROR,
    REQUEST_INTERRUPTED,
    INVALID_REQUEST,
    INVALID_TARGET_URL,

    // Upstream processing
    TARGET_HTTP_ERROR,
    TARGET_TIMEOUT,
    TARGET_ERROR,

    // Gateway processing
    INTERNAL_ERROR,
    UNKNOWN
}