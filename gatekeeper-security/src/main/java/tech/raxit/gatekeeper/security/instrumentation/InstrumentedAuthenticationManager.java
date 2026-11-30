package tech.raxit.gatekeeper.security.instrumentation;

import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;

@Slf4j
@RequiredArgsConstructor
public class InstrumentedAuthenticationManager implements AuthenticationManager {

    private final AuthenticationManager delegate;

    private final SecurityInstrumentation instrumentation;

    private final HttpServletRequest request;

    @Override
    public Authentication authenticate(@NonNull Authentication authentication) throws AuthenticationException {
        long startedAt = System.nanoTime();

        Authentication result;

        try {
            result = delegate.authenticate(authentication);
        } catch (AuthenticationException exception) {
            long duration = System.nanoTime() - startedAt;

            recordFailedEvent(exception, duration);

            throw exception;
        }

        long duration = System.nanoTime() - startedAt;

        recordSuccessEvent(result, duration);

        return result;
    }

    private void recordSuccessEvent(Authentication result, long duration) {
        try {
            instrumentation.authenticationSucceeded(
                    request,
                    result,
                    duration
            );
        } catch (RuntimeException instrumentationException) {
            log.warn(
                    "Failed to record authentication success",
                    instrumentationException
            );
        }
    }

    private void recordFailedEvent(AuthenticationException exception, long duration) {
        try {
            instrumentation.authenticationFailed(request, exception, duration);
        } catch (RuntimeException instrumentationException) {
            log.warn(
                    "Failed to record authentication failure",
                    instrumentationException
            );
        }
    }


}
