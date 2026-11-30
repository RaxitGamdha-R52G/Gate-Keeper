# Smart Gateway Service

The servlet-based data plane of Gatekeeper. Authenticates incoming requests, applies tenant-specific routing and traffic policies, 
proxies requests to upstream HTTP services, and publishes request analytics.

**Port:** 8080 · **Stack:** Java 25, Spring Boot 4.1.1, Spring MVC, RestClient, Redis, Kafka, Spring Security.

## Request lifecycle

```mermaid
flowchart TD
    A[Analytics filter] --> B[JWT authentication and authorization]
    B --> C[Tenant-scoped route matching]
    C --> D[Method validation and rate limiting]
    D --> E[Body, target URL and request headers]
    E --> F[Idempotency lookup when applicable]
    F -->|Forward| G[Upstream HTTP request]
    F -->|Replay| H[Response]
    G --> H
    H --> I[Finalize analytics and publish]
```

Security and policy failures also finalize analytics through the outer filter.

## Features

- Tenant-scoped path matching with specificity ordering and active route filtering.
- JWT access restricted to organization administrators with the gateway audience.
- Redis-backed fixed-window rate limiting (60 seconds), scoped by organization, route and authenticated username.
- Redis-backed idempotency reservations, request fingerprints and cached response replay. Processing TTL is 10 minutes; completed response TTL is 24 hours.
- Configurable upstream timeout and HTTP method restrictions.
- Request/response header rules and correlation IDs. Incoming bearer credentials are removed before configured upstream request header rules are applied.
- Initial route loading from the management service and Kafka-triggered configuration refresh.
- Asynchronous analytics publication with authentication and authorization timings, route attribution, policy outcomes and upstream measurements.

## Main components

| Class | Responsibility |
|---|---|
| `GatewayController`, `GatewayService` | Proxy entry point and policy orchestration |
| `RouteRegistry`, `GatewayConfigurationLoader` | Route lookup and configuration loading |
| `ManagementApiClient`, `ConfigurationEventConsumer` | Management API and Kafka configuration integration |
| `RateLimitService`, `IdempotencyService` | Redis traffic policies |
| `TargetUrlResolver`, `TargetApiClient` | Target resolution and upstream HTTP calls |
| `HeaderRuleService` | Header transformations |
| `GatewayAnalyticsFilter`, `GatewayAnalyticsContext` | Request lifecycle and stage timings |
| `GatewaySecurityInstrumentation` | Security callbacks and verified organization attribution |
| `GatewayAnalyticsPublisher` | Asynchronous Kafka analytics publishing |

## HTTP interface

`GET /health` is public. The proxy controller accepts GET, POST, PUT, PATCH, DELETE, HEAD and OPTIONS on `/**`, subject to configured route methods and JWT authorization.

```bash
curl -i http://localhost:8080/org-slug/path/to/protected/endpoint \
  -H "Authorization: Bearer $TOKEN"
```

For an idempotency-enabled operation, supply `Idempotency-Key` when required. A replay returns `X-Idempotency-Replayed: true`; 
conflicting fingerprints return 409. Rate limit responses expose `X-RateLimit-Limit`, `X-RateLimit-Remaining` and, on rejection, `Retry-After`.

| Status | Typical gateway outcome |
|---|---|
| 400 | Invalid request or idempotency key |
| 401 / 403 | Authentication or authorization failure |
| 404 / 405 | Missing route or disallowed method |
| 409 | Idempotency conflict or in-progress request |
| 429 | Rate limit exceeded |
| 503 | Policy infrastructure unavailable |
| 504 | Upstream timeout |

## Analytics and reliability

The analytics filter runs before Spring Security. Successful authentication records the verified organization even when no route matches. 
Unverified requests are not assigned a tenant. Authentication and HTTP authorization timings are outside the `GatewayService` duration. 
Analytics publication uses a bounded executor and Kafka; it is not a durable request-event outbox. 
Redis reservations do not guarantee exactly-once upstream side effects across failures.

## Build prerequisites

Java 25, Maven and the shared libraries installed in the local Maven repository. From the repository root:

```bash
mvn -f gatekeeper-contracts/pom.xml clean install
mvn -f gatekeeper-web/pom.xml clean install
mvn -f gatekeeper-security/pom.xml clean install
```

## Environment configuration

| Variable | Spring property | Default |
|---|---|---|
| `GATEWAY_USERNAME` | `management.api.username` | Required |
| `GATEWAY_PASSWORD` | `management.api.password` | Required |
| `MANAGEMENT_URL` | `management.api.base-url` | Required |
| `GATEWAY_INSTANCE_ID` | `gateway.instance-id` | Required |
| `GATEKEEPER_CONFIGURATION_TOPIC` | `gateway.kafka.configuration-topic` | `gateway-configuration-events` |
| `GATEKEEPER_CONFIGURATION_GROUP` | `gateway.kafka.configuration-group` | `smart-gateway-configuration` |
| `GATEKEEPER_KAFKA_SERVERS` | `spring.kafka.bootstrap-servers` | `localhost:9092` |
| `GATEKEEPER_ANALYTICS_TOPIC` | `gateway.kafka.analytics-topic` | `gateway-analytics-events` |
| `GATEKEEPER_ANALYTICS_PARTITIONS` | `gateway.kafka.analytics-partitions` | `3` |
| `GATEKEEPER_ANALYTICS_REPLICAS` | `gateway.kafka.analytics-replicas` | `3` |
| `GATEKEEPER_ANALYTICS_MIN_ISR` | `gateway.kafka.analytics-min-insync-replicas` | `2` |
| `GATEKEEPER_ANALYTICS_RETENTION_MS` | `gateway.kafka.analytics-retention-ms` | `604800000` |
| `REDIS_HOST` | `spring.data.redis.host` | `localhost` |
| `REDIS_PORT` | `spring.data.redis.port` | `6379` |
| `REDIS_DATABASE` | `spring.data.redis.database` | `0` |
| `REDIS_PASSWORD` | `spring.data.redis.password` | Empty string |
| `GATEKEEPER_JWT_PUBLIC_KEY` | `security.jwt.public-key` | Required |
| `GATEKEEPER_JWT_ISSUER` | `security.jwt.issuer` | `gatekeeper-api-management` |

The `local` profile binds to loopback, uses instance ID `gateway-local-01` and single-replica analytics topic settings. 
It does not disable JWT security.

## Build and run

From the repository root, after configuring the environment and starting the required infrastructure:

```bash
mvn -f smart-gateway-service/pom.xml clean test
mvn -f smart-gateway-service/pom.xml spring-boot:run
```

Environment variables configured in an IDE must also be supplied to terminal Maven runs. Do not commit credentials or private keys.

For local development, add `-Dspring-boot.run.profiles=local` to the run command.

## Testing

- `GatewayJwtIntegrationTest`: real signed JWTs, rejection cases and analytics capture.
- `GatewaySecurityTest`: HTTP access rules.
- `GatewaySecurityInstrumentationTest`: security callback behavior.
- `RouteRegistryTest`: tenant isolation and route matching.
- `GatewayServiceTest`: service orchestration and tenant identity.
- `SmartGatewayServiceApplicationTests`: context startup.