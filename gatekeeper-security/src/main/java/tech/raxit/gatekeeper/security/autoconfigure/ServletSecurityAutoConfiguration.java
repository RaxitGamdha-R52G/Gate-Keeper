package tech.raxit.gatekeeper.security.autoconfigure;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.web.BearerTokenAuthenticationEntryPoint;
import org.springframework.security.oauth2.server.resource.web.access.BearerTokenAccessDeniedHandler;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.web.servlet.HandlerExceptionResolver;
import tech.raxit.gatekeeper.security.config.SecurityConfigurer;
import tech.raxit.gatekeeper.security.instrumentation.SafeSecurityInstrumentation;
import tech.raxit.gatekeeper.security.instrumentation.SecurityInstrumentation;
import tech.raxit.gatekeeper.web.exception.ApiException;

import java.io.IOException;

@AutoConfiguration(after = JwtAutoConfiguration.class)
@ConditionalOnWebApplication(
        type = ConditionalOnWebApplication.Type.SERVLET
)
@ConditionalOnProperty(
        prefix = "security.jwt",
        name = "enabled",
        havingValue = "true"
)
public class ServletSecurityAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean(AuthenticationEntryPoint.class)
    public AuthenticationEntryPoint authenticationEntryPoint(
            @Qualifier("handlerExceptionResolver") HandlerExceptionResolver exceptionResolver,
            SecurityInstrumentation securityInstrumentation
    ) {
        BearerTokenAuthenticationEntryPoint delegate =
                new BearerTokenAuthenticationEntryPoint();

        SafeSecurityInstrumentation safeInstrumentation =
                new SafeSecurityInstrumentation(securityInstrumentation);

        return (request, response, exception) -> {
            safeInstrumentation.authenticationRequired(
                    request,
                    exception
            );

            delegate.commence(request, response, exception);

            HttpStatus status =
                    HttpStatus.valueOf(response.getStatus());

            String message = switch (status) {
                case BAD_REQUEST -> "Invalid authentication request";

                case FORBIDDEN -> "Access denied";

                default -> "Authentication is required or token is invalid";
            };

            resolveSecurityException(
                    exceptionResolver,
                    request,
                    response,
                    new ApiException(status, message)
            );
        };
    }

    @Bean
    @ConditionalOnMissingBean(AccessDeniedHandler.class)
    public AccessDeniedHandler accessDeniedHandler(
            @Qualifier("handlerExceptionResolver") HandlerExceptionResolver exceptionResolver,
            SecurityInstrumentation securityInstrumentation
    ) {
        BearerTokenAccessDeniedHandler delegate =
                new BearerTokenAccessDeniedHandler();

        SafeSecurityInstrumentation safeInstrumentation =
                new SafeSecurityInstrumentation(securityInstrumentation);

        return (request, response, exception) -> {
            safeInstrumentation.accessDenied(
                    request,
                    exception
            );

            delegate.handle(request, response, exception);

            resolveSecurityException(
                    exceptionResolver,
                    request,
                    response,
                    new ApiException(
                            HttpStatus.FORBIDDEN,
                            "You do not have permission to access this resource"
                    )
            );
        };
    }

    @Bean
    @ConditionalOnMissingBean(SecurityConfigurer.class)
    public SecurityConfigurer securityConfigurer(
            JwtAuthenticationConverter jwtAuthenticationConverter,
            AuthenticationEntryPoint authenticationEntryPoint,
            AccessDeniedHandler accessDeniedHandler,
            SecurityInstrumentation securityInstrumentation,
            JwtDecoder jwtDecoder
    ) {
        return new SecurityConfigurer(
                jwtAuthenticationConverter,
                authenticationEntryPoint,
                accessDeniedHandler,
                new SafeSecurityInstrumentation(
                        securityInstrumentation
                ),
                jwtDecoder
        );
    }

    @Bean
    @ConditionalOnMissingBean(SecurityInstrumentation.class)
    public SecurityInstrumentation securityInstrumentation() {
        return new SecurityInstrumentation() {
        };
    }

    private void resolveSecurityException(
            HandlerExceptionResolver exceptionResolver,
            HttpServletRequest request,
            HttpServletResponse response,
            ApiException exception
    ) throws IOException {
        if (response.isCommitted()) {
            return;
        }

        var result = exceptionResolver.resolveException(
                request,
                response,
                null,
                exception
        );

        if (result == null && !response.isCommitted()) {
            response.sendError(
                    exception.getStatus().value()
            );
        }
    }
}
