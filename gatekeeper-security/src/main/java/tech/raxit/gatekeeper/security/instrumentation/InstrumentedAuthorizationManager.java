package tech.raxit.gatekeeper.security.instrumentation;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.authorization.AuthorizationResult;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;

import java.util.function.Supplier;

@Slf4j
@RequiredArgsConstructor
public class InstrumentedAuthorizationManager implements AuthorizationManager<RequestAuthorizationContext> {

    private final AuthorizationManager<RequestAuthorizationContext> delegate;

    private final SecurityInstrumentation instrumentation;

    @Override
    public @Nullable AuthorizationResult authorize(
            Supplier<? extends @Nullable Authentication> authentication,
            RequestAuthorizationContext object
    ) {
        long startedAt = System.nanoTime();

        AuthorizationResult result = delegate.authorize(authentication, object);

        long duration = System.nanoTime() - startedAt;

        if (result != null) {
            recordCompletedEvent(authentication, object, result, duration);
        }

        return result;
    }

    private void recordCompletedEvent(
            Supplier<? extends @Nullable Authentication> authentication,
            RequestAuthorizationContext object, AuthorizationResult result,
            long duration
    ) {
        try {
            instrumentation.authorizationCompleted(
                    object.getRequest(),
                    authentication.get(),
                    result.isGranted(),
                    duration
            );
        } catch (RuntimeException exception) {
            log.warn(
                    "Failed to record authorization decision",
                    exception
            );
        }
    }
}