package tech.raxit.gatekeeper.gateway.analytics;

import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationServiceException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.stereotype.Component;
import tech.raxit.gatekeeper.contracts.analytics.AuthenticationOutcome;
import tech.raxit.gatekeeper.contracts.analytics.GatewayOutcome;
import tech.raxit.gatekeeper.security.identity.CurrentIdentity;
import tech.raxit.gatekeeper.security.instrumentation.SecurityInstrumentation;

@Component
@RequiredArgsConstructor
public class GatewaySecurityInstrumentation implements SecurityInstrumentation {

    private final CurrentIdentity currentIdentity;

    @Override
    public void authenticationSucceeded(
            HttpServletRequest request,
            Authentication authentication,
            long durationNanos
    ) {
        GatewayAnalyticsContext context =
                GatewayAnalyticsContext.get(request);

        if (context == null) {
            return;
        }

        context.recordElapsedDuration(
                AnalyticsStage.AUTHENTICATION,
                durationNanos
        );

        context.setAuthenticationOutcome(
                AuthenticationOutcome.AUTHENTICATED
        );

        Long organizationId =
                currentIdentity.getOrganizationIdOrNull(
                        authentication
                );

        if (organizationId != null) {
            context.recordOrganization(organizationId);
        }
    }

    @Override
    public void authenticationFailed(
            HttpServletRequest request,
            AuthenticationException exception,
            long durationNanos
    ) {
        GatewayAnalyticsContext context =
                GatewayAnalyticsContext.get(request);

        if (context == null) {
            return;
        }

        context.recordElapsedDuration(
                AnalyticsStage.AUTHENTICATION,
                durationNanos
        );

        if (exception instanceof AuthenticationServiceException) {
            context.setOutcome(
                    GatewayOutcome.INTERNAL_ERROR
            );
            return;
        }

        recordInvalidCredentials(context);
    }

    @Override
    public void authorizationCompleted(
            HttpServletRequest request,
            Authentication authentication,
            boolean granted,
            long durationNanos
    ) {
        GatewayAnalyticsContext context =
                GatewayAnalyticsContext.get(request);

        if (context == null) {
            return;
        }

        context.recordElapsedDuration(
                AnalyticsStage.AUTHORIZATION,
                durationNanos
        );
    }

    @Override
    public void authenticationRequired(
            HttpServletRequest request,
            AuthenticationException exception
    ) {
        GatewayAnalyticsContext context =
                GatewayAnalyticsContext.get(request);

        if (context == null) {
            return;
        }

        if (context.getOutcome() == GatewayOutcome.INTERNAL_ERROR) {
            return;
        }

        if (context.getAuthenticationOutcome()
                == AuthenticationOutcome.INVALID_CREDENTIALS) {
            return;
        }

        if (exception instanceof OAuth2AuthenticationException) {
            recordInvalidCredentials(context);
            return;
        }

        context.setAuthenticationOutcome(
                AuthenticationOutcome.MISSING_CREDENTIALS
        );

        context.setOutcome(
                GatewayOutcome.AUTHENTICATION_REQUIRED
        );
    }

    @Override
    public void accessDenied(
            HttpServletRequest request,
            AccessDeniedException exception
    ) {
        GatewayAnalyticsContext context =
                GatewayAnalyticsContext.get(request);

        if (context == null) {
            return;
        }

        context.setAuthenticationOutcome(
                AuthenticationOutcome.ACCESS_DENIED
        );

        context.setOutcome(
                GatewayOutcome.ACCESS_DENIED
        );
    }

    private void recordInvalidCredentials(
            GatewayAnalyticsContext context
    ) {
        context.setAuthenticationOutcome(
                AuthenticationOutcome.INVALID_CREDENTIALS
        );

        context.setOutcome(
                GatewayOutcome.AUTHENTICATION_FAILED
        );
    }
}