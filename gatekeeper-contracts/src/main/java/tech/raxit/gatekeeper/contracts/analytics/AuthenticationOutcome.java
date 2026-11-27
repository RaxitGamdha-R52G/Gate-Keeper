package tech.raxit.gatekeeper.contracts.analytics;

public enum AuthenticationOutcome {

    NOT_EVALUATED,
    NOT_REQUIRED,
    AUTHENTICATED,
    MISSING_CREDENTIALS,
    INVALID_CREDENTIALS,
    ACCESS_DENIED
}