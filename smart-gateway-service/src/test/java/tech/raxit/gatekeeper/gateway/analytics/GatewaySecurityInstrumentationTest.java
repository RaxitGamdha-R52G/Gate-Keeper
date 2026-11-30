package tech.raxit.gatekeeper.gateway.analytics;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.authentication.AuthenticationServiceException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import tech.raxit.gatekeeper.contracts.analytics.AuthenticationOutcome;
import tech.raxit.gatekeeper.contracts.analytics.GatewayOutcome;
import tech.raxit.gatekeeper.security.identity.CurrentIdentity;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class GatewaySecurityInstrumentationTest {

    @Mock
    private CurrentIdentity currentIdentity;

    @Mock
    private GatewayAnalyticsContext context;

    @Mock
    private Authentication authentication;

    private MockHttpServletRequest request;

    private GatewaySecurityInstrumentation instrumentation;

    @BeforeEach
    void setUp() {
        request = new MockHttpServletRequest();

        instrumentation =
                new GatewaySecurityInstrumentation(
                        currentIdentity
                );
    }

    @Test
    void shouldRecordSuccessfulAuthentication() {
        when(currentIdentity.getOrganizationIdOrNull(authentication))
                .thenReturn(1L);

        try (MockedStatic<GatewayAnalyticsContext> mocked =
                     mockStatic(GatewayAnalyticsContext.class)) {

            mocked.when(() -> GatewayAnalyticsContext.get(request))
                    .thenReturn(context);

            instrumentation.authenticationSucceeded(
                    request,
                    authentication,
                    100L
            );

            verify(context).recordElapsedDuration(
                    AnalyticsStage.AUTHENTICATION,
                    100L
            );

            verify(context).setAuthenticationOutcome(
                    AuthenticationOutcome.AUTHENTICATED
            );

            verify(context).recordOrganization(1L);

            verify(context, never()).setOutcome(any());
        }
    }

    @Test
    void shouldNotAssignOrganizationToPlatformIdentity() {
        when(currentIdentity.getOrganizationIdOrNull(authentication))
                .thenReturn(null);

        try (MockedStatic<GatewayAnalyticsContext> mocked =
                     mockStatic(GatewayAnalyticsContext.class)) {

            mocked.when(() -> GatewayAnalyticsContext.get(request))
                    .thenReturn(context);

            instrumentation.authenticationSucceeded(
                    request,
                    authentication,
                    100L
            );

            verify(context).setAuthenticationOutcome(
                    AuthenticationOutcome.AUTHENTICATED
            );

            verify(context, never()).recordOrganization(any());
        }
    }

    @Test
    void shouldRecordInvalidCredentials() {
        try (MockedStatic<GatewayAnalyticsContext> mocked =
                     mockStatic(GatewayAnalyticsContext.class)) {

            mocked.when(() -> GatewayAnalyticsContext.get(request))
                    .thenReturn(context);

            instrumentation.authenticationFailed(
                    request,
                    new BadCredentialsException("Invalid JWT"),
                    200L
            );

            verify(context).recordElapsedDuration(
                    AnalyticsStage.AUTHENTICATION,
                    200L
            );

            verify(context).setAuthenticationOutcome(
                    AuthenticationOutcome.INVALID_CREDENTIALS
            );

            verify(context).setOutcome(
                    GatewayOutcome.AUTHENTICATION_FAILED
            );

            verifyNoInteractions(currentIdentity);
        }
    }

    @Test
    void shouldRecordInternalAuthenticationFailure() {
        try (MockedStatic<GatewayAnalyticsContext> mocked =
                     mockStatic(GatewayAnalyticsContext.class)) {

            mocked.when(() -> GatewayAnalyticsContext.get(request))
                    .thenReturn(context);

            instrumentation.authenticationFailed(
                    request,
                    new AuthenticationServiceException(
                            "Authentication service failed"
                    ),
                    200L
            );

            verify(context).recordElapsedDuration(
                    AnalyticsStage.AUTHENTICATION,
                    200L
            );

            verify(context).setOutcome(
                    GatewayOutcome.INTERNAL_ERROR
            );

            verify(context, never()).setAuthenticationOutcome(
                    AuthenticationOutcome.INVALID_CREDENTIALS
            );
        }
    }

    @Test
    void shouldRecordAuthorizationDuration() {
        try (MockedStatic<GatewayAnalyticsContext> mocked =
                     mockStatic(GatewayAnalyticsContext.class)) {

            mocked.when(() -> GatewayAnalyticsContext.get(request))
                    .thenReturn(context);

            instrumentation.authorizationCompleted(
                    request,
                    authentication,
                    true,
                    300L
            );

            verify(context).recordElapsedDuration(
                    AnalyticsStage.AUTHORIZATION,
                    300L
            );

            verify(context, never()).setOutcome(any());
        }
    }

    @Test
    void shouldNotTreatEveryDeniedDecisionAsForbidden() {
        try (MockedStatic<GatewayAnalyticsContext> mocked =
                     mockStatic(GatewayAnalyticsContext.class)) {

            mocked.when(() -> GatewayAnalyticsContext.get(request))
                    .thenReturn(context);

            instrumentation.authorizationCompleted(
                    request,
                    authentication,
                    false,
                    300L
            );

            verify(context).recordElapsedDuration(
                    AnalyticsStage.AUTHORIZATION,
                    300L
            );

            verify(context, never()).setOutcome(any());

            verify(context, never())
                    .setAuthenticationOutcome(any());
        }
    }

    @Test
    void shouldRecordMissingCredentials() {
        try (MockedStatic<GatewayAnalyticsContext> mocked =
                     mockStatic(GatewayAnalyticsContext.class)) {

            mocked.when(() -> GatewayAnalyticsContext.get(request))
                    .thenReturn(context);

            instrumentation.authenticationRequired(
                    request,
                    new AuthenticationCredentialsNotFoundException(
                            "Authentication required"
                    )
            );

            verify(context).setAuthenticationOutcome(
                    AuthenticationOutcome.MISSING_CREDENTIALS
            );

            verify(context).setOutcome(
                    GatewayOutcome.AUTHENTICATION_REQUIRED
            );

            verify(context, never())
                    .recordElapsedDuration(any(), anyLong());

            verifyNoInteractions(currentIdentity);
        }
    }

    @Test
    void shouldPreservePreviouslyRecordedInvalidCredentials() {
        when(context.getAuthenticationOutcome())
                .thenReturn(
                        AuthenticationOutcome.INVALID_CREDENTIALS
                );

        try (MockedStatic<GatewayAnalyticsContext> mocked =
                     mockStatic(GatewayAnalyticsContext.class)) {

            mocked.when(() -> GatewayAnalyticsContext.get(request))
                    .thenReturn(context);

            instrumentation.authenticationRequired(
                    request,
                    new BadCredentialsException("Invalid JWT")
            );

            verify(context, never())
                    .setAuthenticationOutcome(any());

            verify(context, never()).setOutcome(any());

            verify(context, never())
                    .recordElapsedDuration(any(), anyLong());
        }
    }

    @Test
    void shouldPreserveInternalAuthenticationError() {
        when(context.getOutcome())
                .thenReturn(GatewayOutcome.INTERNAL_ERROR);

        try (MockedStatic<GatewayAnalyticsContext> mocked =
                     mockStatic(GatewayAnalyticsContext.class)) {

            mocked.when(() -> GatewayAnalyticsContext.get(request))
                    .thenReturn(context);

            instrumentation.authenticationRequired(
                    request,
                    new AuthenticationServiceException(
                            "Internal failure"
                    )
            );

            verify(context, never())
                    .setAuthenticationOutcome(any());

            verify(context, never()).setOutcome(any());
        }
    }

    @Test
    void shouldRecordMalformedBearerCredentials() {
        try (MockedStatic<GatewayAnalyticsContext> mocked =
                     mockStatic(GatewayAnalyticsContext.class)) {

            mocked.when(() -> GatewayAnalyticsContext.get(request))
                    .thenReturn(context);

            instrumentation.authenticationRequired(
                    request,
                    new OAuth2AuthenticationException(
                            "invalid_request"
                    )
            );

            verify(context).setAuthenticationOutcome(
                    AuthenticationOutcome.INVALID_CREDENTIALS
            );

            verify(context).setOutcome(
                    GatewayOutcome.AUTHENTICATION_FAILED
            );

            verify(context, never())
                    .recordElapsedDuration(any(), anyLong());
        }
    }

    @Test
    void shouldRecordAccessDenied() {
        try (MockedStatic<GatewayAnalyticsContext> mocked =
                     mockStatic(GatewayAnalyticsContext.class)) {

            mocked.when(() -> GatewayAnalyticsContext.get(request))
                    .thenReturn(context);

            instrumentation.accessDenied(
                    request,
                    new AccessDeniedException("Access denied")
            );

            verify(context).setAuthenticationOutcome(
                    AuthenticationOutcome.ACCESS_DENIED
            );

            verify(context).setOutcome(
                    GatewayOutcome.ACCESS_DENIED
            );
        }
    }

    @Test
    void shouldIgnoreRequestsWithoutAnalyticsContext() {
        try (MockedStatic<GatewayAnalyticsContext> mocked =
                     mockStatic(GatewayAnalyticsContext.class)) {

            mocked.when(() -> GatewayAnalyticsContext.get(request))
                    .thenReturn(null);

            assertDoesNotThrow(() ->
                    instrumentation.authenticationSucceeded(
                            request, authentication, 100L
                    )
            );

            assertDoesNotThrow(() ->
                    instrumentation.authenticationFailed(
                            request,
                            new BadCredentialsException("Invalid JWT"),
                            100L
                    )
            );

            assertDoesNotThrow(() ->
                    instrumentation.authorizationCompleted(
                            request, authentication, false, 100L
                    )
            );

            assertDoesNotThrow(() ->
                    instrumentation.authenticationRequired(
                            request,
                            new BadCredentialsException("Missing JWT")
                    )
            );

            assertDoesNotThrow(() ->
                    instrumentation.accessDenied(
                            request,
                            new AccessDeniedException("Access denied")
                    )
            );

            verifyNoInteractions(context, currentIdentity);
        }
    }
}