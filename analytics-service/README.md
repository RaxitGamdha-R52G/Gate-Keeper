# Analytics Service

Consumes gateway access events, stores validated events in MongoDB and exposes tenant-aware analytical queries.

**Port:** 8082 · **Stack:** Java 25, Spring Boot 4.1.1, Spring MVC, Spring Security, Spring AOP, Kafka, MongoDB.

## Architecture

```mermaid
flowchart LR
    Gateway --> Kafka --> Consumer --> Validator --> Ingestion --> MongoDB
    Consumer --> DLT[Dead-letter topic]
    Client --> Security --> Controller --> Aspect --> QueryService --> QueryRepository --> MongoDB
```

## Ingestion and storage

`GatewayAnalyticsConsumer` deserializes events and validates them with `GatewayAnalyticsValidator`. 
`AnalyticsIngestionService` maps events to `GatewayAnalyticsDocument` and inserts them through the repository. 
Duplicate-key errors are treated as already-ingested events. Kafka error handling provides retry and dead-letter processing. 
MongoDB indexes cover organization/time, route/time, status/time, correlation ID and global time; 
an `expiresAt` TTL index supports automatic expiration. Default retention is 30 days.

## API reference

The API is disabled by default. Enable it using `GATEKEEPER_ANALYTICS_API_ENABLED=true` or the `local` profile. 
All analytics endpoints require a JWT with the analytics audience and either `SUPER_ADMIN` or `ORGANIZATION_ADMIN`.

All endpoints below use GET and the prefix `/api/v1/analytics`.

| Path | Description |
|---|---|
| `/traffic` | Request counts, status classes, success/error rates and throughput |
| `/latency` | Stage latency statistics and percentiles; `metric` defaults to `TOTAL` |
| `/distributions/http-status` | Gateway HTTP status counts |
| `/distributions/upstream-status` | Upstream HTTP status counts |
| `/distributions/gateway-outcome` | Gateway processing outcomes |
| `/distributions/authentication-outcome` | Authentication outcomes |
| `/rate-limits` | Rate-limit evaluations and rejections |
| `/idempotency` | Idempotency evaluations, replays and conflicts |
| `/processing` | Individual and derived processing-stage statistics |

`GET /health` is public.

### Query parameters

| Parameter | Meaning |
|---|---|
| `from`, `to` | ISO-8601 time bounds |
| `organizationId` | Organization filter, constrained by authenticated identity |
| `routeDatabaseId` | Database ID of a route |
| `gatewayInstanceId` | Gateway instance filter |
| `httpMethod` | HTTP method filter |

```bash
curl -G http://localhost:8082/api/v1/analytics/latency \
  -H "Authorization: Bearer $TOKEN" \
  --data-urlencode 'from=2026-11-30T10:00:00Z' \
  --data-urlencode 'to=2026-11-30T11:00:00Z' \
  --data-urlencode 'metric=AUTHENTICATION'
```

## Authorization and tenant isolation

`AnalyticsQueryAspect` validates and authorizes query filters before query service execution. 
`AnalyticsAuthorization` forces organization administrators to their verified tenant and rejects cross-tenant filters. 
Super administrators can query across organizations. An authenticated unmatched route may have an organization ID but no route ID; 
unauthenticated events have no verified tenant. Route-filtered queries exclude events without that route.

## Timing semantics

Raw event durations are nanoseconds; latency responses report milliseconds. A null stage duration means the stage was not measured, 
not that it took zero time. Authentication and authorization occur outside the gateway service duration.

| Latency metric |
|---|
| `TOTAL` |
| `GATEWAY` |
| `AUTHENTICATION` |
| `AUTHORIZATION` |
| `ROUTE_MATCHING` |
| `METHOD_VALIDATION` |
| `RATE_LIMIT` |
| `REQUEST_BODY_READ` |
| `TARGET_RESOLUTION` |
| `REQUEST_HEADER_TRANSFORMATION` |
| `IDEMPOTENCY_LOOKUP` |
| `UPSTREAM` |
| `IDEMPOTENCY_COMPLETION` |
| `RESPONSE_HEADER_TRANSFORMATION` |

Derived processing metrics include:-

`EXCLUSIVE_GATEWAY` (gateway - upstream), <br>
`NON_UPSTREAM` (total - upstream), <br>
`OUTSIDE_GATEWAY` (total - gateway) and <br>
`UNACCOUNTED_GATEWAY` (gateway - measured gateway child stages).

These metrics overlap and should not all be summed.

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
| `GATEKEEPER_ANALYTICS_API_ENABLED` | `gatekeeper.analytics.api.enabled` | `false` |
| `GATEKEEPER_JWT_PUBLIC_KEY` | `security.jwt.public-key` | Required |
| `GATEKEEPER_JWT_ISSUER` | `security.jwt.issuer` | `gatekeeper-api-management` |
| `ANALYTICS_MONGODB_URI` | `spring.mongodb.uri` | Required |
| `GATEKEEPER_KAFKA_SERVERS` | `spring.kafka.bootstrap-servers` | `localhost:9092` |
| `GATEKEEPER_ANALYTICS_TOPIC` | `gatekeeper.analytics.kafka.topic` | `gateway-analytics-events` |
| `GATEKEEPER_ANALYTICS_GROUP` | `gatekeeper.analytics.kafka.group-id` | `analytics-service` |
| `GATEKEEPER_ANALYTICS_CONCURRENCY` | `gatekeeper.analytics.kafka.concurrency` | `3` |
| `GATEKEEPER_ANALYTICS_PARTITIONS` | `gatekeeper.analytics.kafka.dlt-partitions` | `3` |
| `GATEKEEPER_ANALYTICS_REPLICAS` | `gatekeeper.analytics.kafka.dlt-replicas` | `3` |
| `GATEKEEPER_ANALYTICS_MIN_ISR` | `gatekeeper.analytics.kafka.dlt-min-isr` | `2` |

Default query range limit: 30 days; execution timeout: 10 seconds. The `local` profile enables the API and uses single-replica dead-letter topic settings.

## Build and run

From the repository root, after configuring the environment and starting the required infrastructure:

```bash
mvn -f analytics-service/pom.xml clean test
mvn -f analytics-service/pom.xml spring-boot:run
```

Environment variables configured in an IDE must also be supplied to terminal Maven runs. Do not commit credentials or private keys.

## Testing

`AnalyticsControllerTest` covers the HTTP layer; <br>
`AnalyticsQueryServiceTest` covers query behavior; <br>
`AnalyticsServiceApplicationTests` loads the application context. 

The query and context tests require appropriate MongoDB and application configuration. 
Supply the same environment to Maven that is used in the IDE, preferably with an isolated test database.