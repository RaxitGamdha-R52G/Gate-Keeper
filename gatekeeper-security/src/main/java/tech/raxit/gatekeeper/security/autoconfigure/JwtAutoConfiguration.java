package tech.raxit.gatekeeper.security.autoconfigure;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.security.converter.RsaKeyConverters;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import tech.raxit.gatekeeper.contracts.security.JwtClaimNames;
import tech.raxit.gatekeeper.security.config.properties.JwtProperties;
import tech.raxit.gatekeeper.security.identity.CurrentIdentity;
import tech.raxit.gatekeeper.security.validator.JwtClaimsValidator;

import java.io.IOException;
import java.io.InputStream;
import java.security.interfaces.RSAPublicKey;
import java.time.Clock;
import java.util.Objects;

@AutoConfiguration
@ConditionalOnWebApplication(
        type = ConditionalOnWebApplication.Type.SERVLET
)
@ConditionalOnProperty(
        prefix = "security.jwt",
        name = "enabled",
        havingValue = "true"
)
@EnableConfigurationProperties(JwtProperties.class)
public class JwtAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean(RSAPublicKey.class)
    public RSAPublicKey jwtPublicKey(JwtProperties properties) throws IOException {
        try (InputStream inputStream =
                     properties.publicKey().getInputStream()) {

            return Objects.requireNonNull(
                    RsaKeyConverters.x509()
                            .convert(inputStream),
                    "Unable to load JWT public key"
            );
        }
    }

    @Bean
    @ConditionalOnMissingBean(JwtDecoder.class)
    public JwtDecoder jwtDecoder(
            RSAPublicKey jwtPublicKey,
            JwtProperties properties
    ) {
        NimbusJwtDecoder decoder =
                NimbusJwtDecoder
                        .withPublicKey(jwtPublicKey)
                        .signatureAlgorithm(SignatureAlgorithm.RS256)
                        .build();

        JwtTimestampValidator timestampValidator =
                new JwtTimestampValidator(
                        properties.clockSkew()
                );

        JwtIssuerValidator issuerValidator =
                new JwtIssuerValidator(
                        properties.issuer()
                );

        JwtAudienceValidator audienceValidator =
                new JwtAudienceValidator(
                        properties.audience()
                );

        JwtClaimsValidator claimsValidator =
                new JwtClaimsValidator(
                        properties.maxTokenLifetime(),
                        properties.clockSkew(),
                        Clock.systemUTC()
                );

        decoder.setJwtValidator(
                new DelegatingOAuth2TokenValidator<>(
                        timestampValidator,
                        issuerValidator,
                        audienceValidator,
                        claimsValidator
                )
        );

        return decoder;
    }

    @Bean
    @ConditionalOnMissingBean(JwtAuthenticationConverter.class)
    public JwtAuthenticationConverter jwtAuthenticationConverter() {
        JwtGrantedAuthoritiesConverter authoritiesConverter =
                new JwtGrantedAuthoritiesConverter();

        authoritiesConverter.setAuthoritiesClaimName(
                JwtClaimNames.ROLE
        );

        authoritiesConverter.setAuthorityPrefix("ROLE_");

        JwtAuthenticationConverter authenticationConverter =
                new JwtAuthenticationConverter();

        authenticationConverter.setJwtGrantedAuthoritiesConverter(
                authoritiesConverter
        );

        authenticationConverter.setPrincipalClaimName("sub");

        return authenticationConverter;
    }

    @Bean
    @ConditionalOnMissingBean(CurrentIdentity.class)
    public CurrentIdentity currentIdentity() {
        return new CurrentIdentity();
    }
}
