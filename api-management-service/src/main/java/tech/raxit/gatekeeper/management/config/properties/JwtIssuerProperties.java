package tech.raxit.gatekeeper.management.config.properties;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.core.io.Resource;

@ConfigurationProperties(prefix = "security.jwt")
public record JwtIssuerProperties(
        Resource privateKey,
        long expirationSeconds
) {
    public JwtIssuerProperties {
        if (privateKey == null) {
            throw new IllegalArgumentException(
                    "JWT private key must be configured"
            );
        }

        if (expirationSeconds <= 0) {
            throw new IllegalArgumentException(
                    "JWT expiration must be positive"
            );
        }
    }
}