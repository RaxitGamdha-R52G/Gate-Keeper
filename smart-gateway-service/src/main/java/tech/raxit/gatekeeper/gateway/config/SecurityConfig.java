package tech.raxit.gatekeeper.gateway.config;

import jakarta.servlet.DispatcherType;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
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

                        .requestMatchers("/health")
                        .permitAll()

                        .anyRequest()
                        .access(
                                securityConfigurer.hasRole(
                                        GatekeeperRoles.ORGANIZATION_ADMIN
                                )
                        )
                )
                .build();
    }
}