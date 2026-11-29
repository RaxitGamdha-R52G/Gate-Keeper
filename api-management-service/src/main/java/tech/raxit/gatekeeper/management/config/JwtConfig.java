package tech.raxit.gatekeeper.management.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.converter.RsaKeyConverters;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import tech.raxit.gatekeeper.management.config.properties.JwtIssuerProperties;
import tech.raxit.gatekeeper.security.config.properties.JwtProperties;

import java.io.IOException;
import java.io.InputStream;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.time.Duration;
import java.util.Objects;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(JwtIssuerProperties.class)
public class JwtConfig {

    @Bean
    public RSAPrivateKey jwtPrivateKey(
            JwtIssuerProperties issuerProperties
    ) throws IOException {

        try (InputStream inputStream =
                     issuerProperties.privateKey().getInputStream()) {

            return Objects.requireNonNull(
                    RsaKeyConverters.pkcs8()
                            .convert(inputStream),
                    "Unable to load JWT private key"
            );
        }
    }

    @Bean
    public JwtEncoder jwtEncoder(
            RSAPublicKey publicKey,
            RSAPrivateKey privateKey,
            JwtProperties jwtProperties,
            JwtIssuerProperties issuerProperties
    ) {
        if (!publicKey.getModulus().equals(privateKey.getModulus())) {
            throw new IllegalStateException(
                    "JWT public and private keys do not match"
            );
        }

        if (Duration.ofSeconds(issuerProperties.expirationSeconds())
                .compareTo(jwtProperties.maxTokenLifetime()) > 0) {
            throw new IllegalStateException(
                    "JWT expiration exceeds maximum lifetime"
            );
        }

        return NimbusJwtEncoder
                .withKeyPair(publicKey, privateKey)
                .algorithm(SignatureAlgorithm.RS256)
                .build();
    }
}
