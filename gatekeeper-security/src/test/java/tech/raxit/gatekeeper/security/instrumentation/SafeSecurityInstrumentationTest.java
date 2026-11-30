package tech.raxit.gatekeeper.security.instrumentation;

import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.Authentication;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SafeSecurityInstrumentationTest {

    @Mock
    private SecurityInstrumentation delegate;

    @Mock
    private HttpServletRequest request;

    @Mock
    private Authentication authentication;

    private SafeSecurityInstrumentation instrumentation;

    @BeforeEach
    void setUp() {
        instrumentation = new SafeSecurityInstrumentation(delegate);
    }

    @Test
    void shouldForwardAllCallbacks() {
        BadCredentialsException authenticationFailure =
                new BadCredentialsException("Invalid JWT");

        AccessDeniedException accessDenied =
                new AccessDeniedException("Access denied");

        instrumentation.authenticationSucceeded(
                request, authentication, 100L
        );

        instrumentation.authenticationFailed(
                request, authenticationFailure, 200L
        );

        instrumentation.authorizationCompleted(
                request, authentication, true, 300L
        );

        instrumentation.authenticationRequired(
                request, authenticationFailure
        );

        instrumentation.accessDenied(
                request, accessDenied
        );

        verify(delegate).authenticationSucceeded(
                request, authentication, 100L
        );

        verify(delegate).authenticationFailed(
                request, authenticationFailure, 200L
        );

        verify(delegate).authorizationCompleted(
                request, authentication, true, 300L
        );

        verify(delegate).authenticationRequired(
                request, authenticationFailure
        );

        verify(delegate).accessDenied(
                request, accessDenied
        );

        verifyNoMoreInteractions(delegate);
    }

    @Test
    void shouldSuppressAuthenticationRequiredCallbackFailure() {
        BadCredentialsException failure =
                new BadCredentialsException("Invalid JWT");

        doThrow(new IllegalStateException("Analytics failed"))
                .when(delegate)
                .authenticationRequired(request, failure);

        assertDoesNotThrow(() ->
                instrumentation.authenticationRequired(
                        request, failure
                )
        );

        verify(delegate).authenticationRequired(
                request, failure
        );
    }

    @Test
    void shouldSuppressAccessDeniedCallbackFailure() {
        AccessDeniedException failure =
                new AccessDeniedException("Access denied");

        doThrow(new IllegalStateException("Analytics failed"))
                .when(delegate)
                .accessDenied(request, failure);

        assertDoesNotThrow(() ->
                instrumentation.accessDenied(
                        request, failure
                )
        );

        verify(delegate).accessDenied(request, failure);
    }
}