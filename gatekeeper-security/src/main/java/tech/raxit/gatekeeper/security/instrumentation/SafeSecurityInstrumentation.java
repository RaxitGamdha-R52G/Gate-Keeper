package tech.raxit.gatekeeper.security.instrumentation;

import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;

@Slf4j
@RequiredArgsConstructor
public class SafeSecurityInstrumentation implements SecurityInstrumentation {

    private final SecurityInstrumentation delegate;

    @Override
    public void authenticationSucceeded(
            HttpServletRequest request,
            Authentication authentication,
            long durationNanos
    ) {
        safely("authenticationSucceeded", () ->
                delegate.authenticationSucceeded(
                        request,
                        authentication,
                        durationNanos
                )
        );
    }

    @Override
    public void authenticationFailed(
            HttpServletRequest request,
            AuthenticationException exception,
            long durationNanos
    ) {
        safely("authenticationFailed", () ->
                delegate.authenticationFailed(
                        request,
                        exception,
                        durationNanos
                )
        );
    }

    @Override
    public void authorizationCompleted(
            HttpServletRequest request,
            Authentication authentication,
            boolean granted,
            long durationNanos
    ) {
        safely("authorizationCompleted", () ->
                delegate.authorizationCompleted(
                        request,
                        authentication,
                        granted,
                        durationNanos
                )
        );
    }

    @Override
    public void authenticationRequired(
            HttpServletRequest request,
            AuthenticationException exception
    ) {
        safely("authenticationRequired", () ->
                delegate.authenticationRequired(
                        request,
                        exception
                )
        );
    }

    @Override
    public void accessDenied(
            HttpServletRequest request,
            AccessDeniedException exception
    ) {
        safely("accessDenied", () ->
                delegate.accessDenied(
                        request,
                        exception
                )
        );
    }

    private void safely(String operation, Runnable callback) {
        try {
            callback.run();
        } catch (RuntimeException exception) {
            log.warn(
                    "Security instrumentation failed: {}",
                    operation,
                    exception
            );
        }
    }
}