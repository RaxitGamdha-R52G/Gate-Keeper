# Gatekeeper Security

Shared Spring Security resource-server configuration, JWT validation, authenticated identity access and optional security 
instrumentation for Gatekeeper servlet applications. 
This module does not issue tokens or define service-specific route policies.

## Architecture

```mermaid
flowchart TD
    A[Bearer token] --> B[InstrumentedAuthenticationManager]
    B --> C[JwtAuthenticationProvider]
    C --> D[NimbusJwtDecoder and validators]
    D --> E[Authenticated identity]
    E --> F[HTTP authorization manager]
    F --> G[Service controller]
    B --> H[SecurityInstrumentation]
    F --> H
```

## Components

| Type | Responsibility |
|---|---|
| `JwtAutoConfiguration` | RSA public key, decoder, validators, converter and identity bean |
| `JwtProperties` | JWT trust and lifetime settings |
| `JwtClaimsValidator` | Required claims, role and organization constraints |
| `ServletSecurityAutoConfiguration` | Shared security handlers, configurer and instrumentation defaults |
| `SecurityConfigurer` | Stateless resource-server setup and instrumented authorization helpers |
| `CurrentIdentity` | Access to verified JWT identity and organization |
| `SecurityInstrumentation` | Optional callbacks for security outcomes and timings |
| `SafeSecurityInstrumentation` | Isolates runtime failures in callbacks |
| `InstrumentedAuthenticationManager` | Measures delegated authentication |
| `InstrumentedAuthorizationManager` | Measures delegated HTTP authorization |

## Configuration

```properties
security.jwt.enabled=true
security.jwt.public-key=file:/path/to/public.pem
security.jwt.issuer=gatekeeper-api-management
security.jwt.audience=gatekeeper-gateway
security.jwt.clock-skew=30s
security.jwt.max-token-lifetime=1h
```

Set the audience for the consuming service. 
Auto-configuration is conditional on a servlet web application and explicit JWT activation. 
The decoder validates RS256 signatures, issuer, audience, timestamps, required subject and token ID, token lifetime, recognized role and organization claims. 
Organization administrators require a positive organization ID; other roles must not carry one. 
The converter maps the role claim to a `ROLE_` authority.

## Integration example

```java
@Bean
SecurityFilterChain securityFilterChain(
        HttpSecurity http,
        SecurityConfigurer securityConfigurer
) throws Exception {
    return securityConfigurer.configure(http)
            .authorizeHttpRequests(auth -> auth
                    .requestMatchers("/health")
                    .permitAll()
                    
                    .anyRequest().access(
                            securityConfigurer.hasRole(
                                    GatekeeperRoles.ORGANIZATION_ADMIN
                            )
                    )
            )
            .build();
}
```

Imports are omitted for brevity. 
The consuming service owns its endpoint access rules and method security. 
Shared configuration disables form login, HTTP Basic, logout, request caching and CSRF for stateless bearer-token APIs. 
Security failures preserve bearer challenge handling and use the shared web exception format.

## Instrumentation

Implement `SecurityInstrumentation` as a Spring bean to receive `authenticationSucceeded`, `authenticationFailed`, `authorizationCompleted`, `authenticationRequired` and `accessDenied` callbacks. 
The default implementation is a no-op. 
Timings use nanoseconds. 
Authentication callbacks receive the authenticated result directly because the security context may not yet be populated. 
Use the `CurrentIdentity` overload accepting `Authentication` when resolving identity in this callback.

Use `SecurityConfigurer.hasRole`, `hasAnyRole` or `instrument` to measure HTTP authorization decisions. 
Plain authorization rules and method-security checks are not automatically timed by these wrappers. 
Missing credentials or malformed bearer headers can bypass the authentication manager; a missing timing is expected in those cases. 
Callback runtime failures are isolated from the security decision.

## Testing

`JwtAutoConfigurationTest` covers JWT validation. `InstrumentedAuthenticationManagerTest`,`InstrumentedAuthorizationManagerTest` 
and `SafeSecurityInstrumentationTest` cover delegation, outcomes and callback failure isolation.

## Maven usage

Java 25 and Maven are required. Install `gatekeeper-contracts` and `gatekeeper-web` first.

From the repository root:

```bash
mvn -f gatekeeper-security/pom.xml clean install
```

Add to the consuming module's `pom.xml`:

```xml
<dependency>
    <groupId>tech.raxit.gatekeeper</groupId>
    <artifactId>gatekeeper-security</artifactId>
    <version>0.0.1-SNAPSHOT</version>
</dependency>
```