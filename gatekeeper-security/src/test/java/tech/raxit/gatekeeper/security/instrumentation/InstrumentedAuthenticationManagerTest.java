package tech.raxit.gatekeeper.security.instrumentation;

import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.Authentication;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class InstrumentedAuthenticationManagerTest {

    @Mock
    private AuthenticationManager delegate;

    @Mock
    private SecurityInstrumentation instrumentation;

    @Mock
    private HttpServletRequest request;

    @Mock
    private Authentication credentials;

    @Mock
    private Authentication authenticatedIdentity;

    private InstrumentedAuthenticationManager manager;

    @BeforeEach
    void setUp() {
        manager = new InstrumentedAuthenticationManager(
                delegate,
                instrumentation,
                request
        );
    }

    @Test
    void shouldReturnOriginalAuthenticationResult() {
        when(delegate.authenticate(credentials))
                .thenReturn(authenticatedIdentity);

        Authentication result =
                manager.authenticate(credentials);

        assertSame(authenticatedIdentity, result);

        verify(delegate).authenticate(credentials);

        verify(instrumentation).authenticationSucceeded(
                same(request),
                same(authenticatedIdentity),
                longThat(duration -> duration >= 0)
        );

        verifyNoMoreInteractions(instrumentation);
    }

    @Test
    void shouldRethrowOriginalAuthenticationException() {
        BadCredentialsException failure =
                new BadCredentialsException("Invalid JWT");

        when(delegate.authenticate(credentials))
                .thenThrow(failure);

        BadCredentialsException thrown = assertThrows(
                BadCredentialsException.class,
                () -> manager.authenticate(credentials)
        );

        assertSame(failure, thrown);

        verify(delegate).authenticate(credentials);

        verify(instrumentation).authenticationFailed(
                same(request),
                same(failure),
                longThat(duration -> duration >= 0)
        );

        verifyNoMoreInteractions(instrumentation);
    }

    @Test
    void shouldPreserveSuccessWhenInstrumentationFails() {
        when(delegate.authenticate(credentials))
                .thenReturn(authenticatedIdentity);

        doThrow(new IllegalStateException("Analytics failed"))
                .when(instrumentation)
                .authenticationSucceeded(
                        same(request),
                        same(authenticatedIdentity),
                        anyLong()
                );

        Authentication result = assertDoesNotThrow(
                () -> manager.authenticate(credentials)
        );

        assertSame(authenticatedIdentity, result);

        verify(delegate).authenticate(credentials);
    }

    @Test
    void shouldPreserveFailureWhenInstrumentationFails() {
        BadCredentialsException failure =
                new BadCredentialsException("Invalid JWT");

        when(delegate.authenticate(credentials))
                .thenThrow(failure);

        doThrow(new IllegalStateException("Analytics failed"))
                .when(instrumentation)
                .authenticationFailed(
                        same(request),
                        same(failure),
                        anyLong()
                );

        BadCredentialsException thrown = assertThrows(
                BadCredentialsException.class,
                () -> manager.authenticate(credentials)
        );

        assertSame(failure, thrown);

        verify(delegate).authenticate(credentials);
    }
}