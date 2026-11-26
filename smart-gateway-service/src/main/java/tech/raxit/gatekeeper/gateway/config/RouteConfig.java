package tech.raxit.gatekeeper.gateway.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.util.pattern.PathPatternParser;

@Configuration
public class RouteConfig {

    @Bean
    public PathPatternParser pathPatternParser() {
        return new PathPatternParser();
    }
}