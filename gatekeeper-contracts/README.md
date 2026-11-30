# Gatekeeper Contracts

Framework-independent Java library defining shared analytics event schemas and security vocabulary. 
It is a Maven JAR, not a runnable service.

## Public contracts

| Type | Purpose |
|---|---|
| `GatewayAnalyticsEvent` | Versioned request event (`CURRENT_SCHEMA_VERSION = 1`) |
| `GatewayTimings` | Total and nullable stage durations in nanoseconds |
| `GatewayOutcome` | Routing, security, policy, upstream and internal outcomes |
| `AuthenticationOutcome` | NOT_EVALUATED, NOT_REQUIRED, AUTHENTICATED, MISSING_CREDENTIALS, INVALID_CREDENTIALS, ACCESS_DENIED |
| `GatekeeperRoles` | SUPER_ADMIN, ORGANIZATION_ADMIN, GATEWAY_SERVICE |
| `JwtClaimNames` | `role`, `organizationId` |
| `JwtAudiences` | `gatekeeper-management`, `gatekeeper-gateway`, `gatekeeper-analytics` |

## Event semantics

Events contain identification, timestamps, gateway instance, optional organization/route metadata, HTTP status and sizes, 
authentication outcome, forwarding flags, rate-limit and idempotency details, gateway outcome and timings. 
Organization and route identifiers may be absent when not established. A null timing is distinct from a zero-duration measurement.

The gateway produces these events and analytics consumes them. 
Keep changes compatible across producers and consumers; coordinate schema version changes when introducing incompatible changes. 
This library does not implement JWT verification, Kafka transport or persistence.

## Maven usage

Java 25 and Maven are required. From the repository root:

```bash
mvn -f gatekeeper-contracts/pom.xml clean install
```

Add to the consuming module's `pom.xml`:

```xml
<dependency>
    <groupId>tech.raxit.gatekeeper</groupId>
    <artifactId>gatekeeper-contracts</artifactId>
    <version>0.0.1-SNAPSHOT</version>
</dependency>
```