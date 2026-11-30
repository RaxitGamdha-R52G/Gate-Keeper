package tech.raxit.gatekeeper.security.instrumentation;

import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.authorization.AuthorizationResult;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;

import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class InstrumentedAuthorizationManagerTest {

    @Mock
    private AuthorizationManager<RequestAuthorizationContext> delegate;

    @Mock
    private SecurityInstrumentation instrumentation;

    @Mock
    private HttpServletRequest request;

    @Mock
    private Authentication authentication;

    private RequestAuthorizationContext context;

    private Supplier<Authentication> authenticationSupplier;

    private InstrumentedAuthorizationManager manager;

    @BeforeEach
    void setUp() {
        context = new RequestAuthorizationContext(request);

        authenticationSupplier = () -> authentication;

        manager = new InstrumentedAuthorizationManager(
                delegate,
                instrumentation
        );
    }

    @Test
    void shouldPreserveGrantedAuthorizationDecision() {
        AuthorizationDecision decision =
                new AuthorizationDecision(true);

        when(delegate.authorize(authenticationSupplier, context))
                .thenReturn(decision);

        AuthorizationResult result =
                manager.authorize(authenticationSupplier, context);

        assertSame(decision, result);
        assertTrue(result.isGranted());

        verify(delegate).authorize(
                authenticationSupplier,
                context
        );

        verify(instrumentation).authorizationCompleted(
                same(request),
                same(authentication),
                eq(true),
                longThat(duration -> duration >= 0)
        );

        verifyNoMoreInteractions(instrumentation);
    }

    @Test
    void shouldPreserveDeniedAuthorizationDecision() {
        AuthorizationDecision decision =
                new AuthorizationDecision(false);

        when(delegate.authorize(authenticationSupplier, context))
                .thenReturn(decision);

        AuthorizationResult result =
                manager.authorize(authenticationSupplier, context);

        assertSame(decision, result);
        assertFalse(result.isGranted());

        verify(delegate).authorize(
                authenticationSupplier,
                context
        );

        verify(instrumentation).authorizationCompleted(
                same(request),
                same(authentication),
                eq(false),
                longThat(duration -> duration >= 0)
        );

        verifyNoMoreInteractions(instrumentation);
    }

    @Test
    void shouldPreserveAbstainedAuthorizationDecision() {
        when(delegate.authorize(authenticationSupplier, context))
                .thenReturn(null);

        AuthorizationResult result =
                manager.authorize(authenticationSupplier, context);

        assertNull(result);

        verify(delegate).authorize(
                authenticationSupplier,
                context
        );

        verifyNoInteractions(instrumentation);
    }

    @Test
    void shouldPreserveGrantedDecisionWhenInstrumentationFails() {
        AuthorizationDecision decision =
                new AuthorizationDecision(true);

        when(delegate.authorize(authenticationSupplier, context))
                .thenReturn(decision);

        doThrow(new IllegalStateException("Analytics failed"))
                .when(instrumentation)
                .authorizationCompleted(
                        same(request),
                        same(authentication),
                        eq(true),
                        anyLong()
                );

        AuthorizationResult result = assertDoesNotThrow(
                () -> manager.authorize(
                        authenticationSupplier,
                        context
                )
        );

        assertSame(decision, result);
        assertTrue(result.isGranted());
    }

    @Test
    void shouldPreserveDeniedDecisionWhenInstrumentationFails() {
        AuthorizationDecision decision =
                new AuthorizationDecision(false);

        when(delegate.authorize(authenticationSupplier, context))
                .thenReturn(decision);

        doThrow(new IllegalStateException("Analytics failed"))
                .when(instrumentation)
                .authorizationCompleted(
                        same(request),
                        same(authentication),
                        eq(false),
                        anyLong()
                );

        AuthorizationResult result = assertDoesNotThrow(
                () -> manager.authorize(
                        authenticationSupplier,
                        context
                )
        );

        assertSame(decision, result);
        assertFalse(result.isGranted());
    }

    @Test
    void shouldPreserveDelegateException() {
        IllegalStateException failure =
                new IllegalStateException("Authorization failed");

        when(delegate.authorize(authenticationSupplier, context))
                .thenThrow(failure);

        IllegalStateException thrown = assertThrows(
                IllegalStateException.class,
                () -> manager.authorize(
                        authenticationSupplier,
                        context
                )
        );

        assertSame(failure, thrown);

        verifyNoInteractions(instrumentation);
    }
}