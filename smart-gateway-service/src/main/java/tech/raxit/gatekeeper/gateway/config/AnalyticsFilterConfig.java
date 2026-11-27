package tech.raxit.gatekeeper.gateway.config;

import jakarta.servlet.DispatcherType;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import tech.raxit.gatekeeper.gateway.analytics.GatewayAnalyticsPublisher;
import tech.raxit.gatekeeper.gateway.filter.GatewayAnalyticsFilter;

import java.util.UUID;

@Configuration(proxyBeanMethods = false)
public class AnalyticsFilterConfig {

    @Bean
    public FilterRegistrationBean<GatewayAnalyticsFilter> gatewayAnalyticsFilterRegistration(
            @Value("${gateway.instance-id}") String gatewayInstanceId,
            GatewayAnalyticsPublisher analyticsPublisher
    ) {
        GatewayAnalyticsFilter filter =
                new GatewayAnalyticsFilter(
                        gatewayInstanceId,
                        analyticsPublisher
                );

        FilterRegistrationBean<GatewayAnalyticsFilter>
                registration = new FilterRegistrationBean<>();

        registration.setFilter(filter);

        registration.setName(
                "gatewayAnalyticsFilter"
        );

        registration.addUrlPatterns("/*");

        registration.setDispatcherTypes(
                DispatcherType.REQUEST
        );

        registration.setOrder(
                Ordered.HIGHEST_PRECEDENCE + 10
        );

        return registration;
    }
}