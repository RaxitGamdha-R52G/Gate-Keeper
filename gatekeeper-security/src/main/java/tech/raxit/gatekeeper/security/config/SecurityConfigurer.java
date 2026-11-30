package tech.raxit.gatekeeper.security.config;

import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authorization.AuthorityAuthorizationManager;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationProvider;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;
import tech.raxit.gatekeeper.security.instrumentation.InstrumentedAuthenticationManager;
import tech.raxit.gatekeeper.security.instrumentation.InstrumentedAuthorizationManager;
import tech.raxit.gatekeeper.security.instrumentation.SecurityInstrumentation;

@RequiredArgsConstructor
public class SecurityConfigurer {

    private final JwtAuthenticationConverter jwtAuthenticationConverter;

    private final AuthenticationEntryPoint authenticationEntryPoint;

    private final AccessDeniedHandler accessDeniedHandler;

    private final SecurityInstrumentation securityInstrumentation;

    private final JwtDecoder jwtDecoder;

    public HttpSecurity configure(HttpSecurity http) {

        JwtAuthenticationProvider jwtAuthenticationProvider =
                new JwtAuthenticationProvider(jwtDecoder);

        jwtAuthenticationProvider.setJwtAuthenticationConverter(
                jwtAuthenticationConverter
        );

        AuthenticationManager authenticationManager =
                new ProviderManager(jwtAuthenticationProvider);

        return http
                .csrf(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .requestCache(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session
                        .sessionCreationPolicy(
                                SessionCreationPolicy.STATELESS
                        )
                )
                .exceptionHandling(exception -> exception
                        .authenticationEntryPoint(
                                authenticationEntryPoint
                        )
                        .accessDeniedHandler(
                                accessDeniedHandler
                        )
                )
                .oauth2ResourceServer(resourceServer -> resourceServer
                        .authenticationEntryPoint(
                                authenticationEntryPoint
                        )
                        .accessDeniedHandler(
                                accessDeniedHandler
                        )
                        .authenticationManagerResolver(request ->
                                new InstrumentedAuthenticationManager(
                                        authenticationManager,
                                        securityInstrumentation,
                                        request
                                )
                        )
                );
    }

    public AuthorizationManager<RequestAuthorizationContext> instrument(
            AuthorizationManager<RequestAuthorizationContext> delegate
    ) {
        return new InstrumentedAuthorizationManager(
                delegate,
                securityInstrumentation
        );
    }

    public AuthorizationManager<RequestAuthorizationContext> hasRole(
            String role
    ) {
        return instrument(
                AuthorityAuthorizationManager.hasRole(role)
        );
    }

    public AuthorizationManager<RequestAuthorizationContext> hasAnyRole(
            String... roles
    ) {
        return instrument(
                AuthorityAuthorizationManager.hasAnyRole(roles)
        );
    }
}
