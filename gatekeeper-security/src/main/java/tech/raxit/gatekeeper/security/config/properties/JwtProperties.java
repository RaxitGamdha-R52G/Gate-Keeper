package tech.raxit.gatekeeper.security.config.properties;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.core.io.Resource;

import java.time.Duration;

@ConfigurationProperties(prefix = "security.jwt")
public record JwtProperties(
        Resource publicKey,
        String issuer,
        String audience,
        Duration clockSkew,
        Duration maxTokenLifetime
) {
    public JwtProperties {
        if (publicKey == null) {
            throw new IllegalArgumentException(
                    "JWT public key must be configured"
            );
        }

        if (issuer == null || issuer.isBlank()) {
            throw new IllegalArgumentException(
                    "JWT issuer must not be blank"
            );
        }

        if (audience == null || audience.isBlank()) {
            throw new IllegalArgumentException(
                    "JWT audience must not be blank"
            );
        }

        if (clockSkew == null || clockSkew.isNegative()) {
            throw new IllegalArgumentException(
                    "JWT clock skew must not be negative"
            );
        }

        if (maxTokenLifetime == null || maxTokenLifetime.isNegative() || maxTokenLifetime.isZero()) {
            throw new IllegalArgumentException(
                    "JWT maximum lifetime must be positive"
            );
        }
    }
}