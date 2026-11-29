package tech.raxit.gatekeeper.management.config;

import jakarta.servlet.DispatcherType;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import tech.raxit.gatekeeper.contracts.security.GatekeeperRoles;
import tech.raxit.gatekeeper.security.config.SecurityConfigurer;

@Configuration(proxyBeanMethods = false)
@EnableMethodSecurity
public class SecurityConfig {

    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            SecurityConfigurer securityConfigurer
    ) {
        return securityConfigurer.configure(http)
                .authorizeHttpRequests(authorize -> authorize
                        .dispatcherTypeMatchers(DispatcherType.ERROR)
                        .permitAll()

                        .requestMatchers(
                                "/health",
                                "/api/auth/login"
                        ).permitAll()

                        .requestMatchers("/api/platform/**")
                        .hasRole(GatekeeperRoles.SUPER_ADMIN)

                        .requestMatchers("/api/tenant/**")
                        .hasRole(GatekeeperRoles.ORGANIZATION_ADMIN)

                        .requestMatchers("/api/gateway/**")
                        .hasRole(GatekeeperRoles.GATEWAY_SERVICE)

                        .anyRequest().denyAll()
                )
                .build();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
