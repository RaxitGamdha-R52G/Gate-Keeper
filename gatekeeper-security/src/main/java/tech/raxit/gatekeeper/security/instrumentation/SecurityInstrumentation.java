package tech.raxit.gatekeeper.security.instrumentation;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;

public interface SecurityInstrumentation {

    default void authenticationSucceeded(
            HttpServletRequest request,
            Authentication authentication,
            long durationNanos
    ) {
    }

    default void authenticationFailed(
            HttpServletRequest request,
            AuthenticationException exception,
            long durationNanos
    ) {
    }

    default void authorizationCompleted(
            HttpServletRequest request,
            Authentication authentication,
            boolean granted,
            long durationNanos
    ) {
    }

    default void authenticationRequired(
            HttpServletRequest request,
            AuthenticationException exception
    ) {
    }

    default void accessDenied(
            HttpServletRequest request,
            AccessDeniedException exception
    ) {
    }
}
