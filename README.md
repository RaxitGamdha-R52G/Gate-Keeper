# GateKeeper

**A Multi-Tenant API Gateway and API Management Platform**

GateKeeper is a Java-based backend platform for centralized API management, secure tenant-aware request routing, traffic policy enforcement 
and event-driven usage analytics. It separates the control plane, runtime data plane and analytics plane while sharing security, 
web error handling and integration contracts across services.

> **Status:** Under active development. Core management, gateway and analytics workflows are implemented and have been exercised in local end-to-end tests.
> Production hardening remains ongoing.

## Architecture

```mermaid
---
config:
  layout: elk
  flowchart:
    nodeSpacing: 50
    rankSpacing: 70
    curve: linear
---
flowchart TB
    subgraph Clients["Clients"]
        direction LR
        Admin["Management Clients"]
        Client["API Clients"]
        Analyst["Analytics Clients"]
    end

    subgraph Services["Gatekeeper Microservices"]
        direction LR
        Management["API Management<br/>:8081"]
        Gateway["Smart Gateway<br/>:8080"]
        Analytics["Analytics Service<br/>:8082"]
    end

    subgraph Infrastructure["Infrastructure"]
        direction LR
        MySQL[(MySQL)]
        Kafka[Apache Kafka]
        Redis[(Redis)]
        MongoDB[(MongoDB)]
    end

    Upstream["Upstream APIs"]

    Admin --> Management
    Client --> Gateway
    Analyst --> Analytics

    Gateway -->|Load configuration| Management

    Management --> MySQL
    Management -->|Configuration events| Kafka

    Kafka -->|Configuration refresh| Gateway
    Gateway --> Redis
    Gateway -->|Access events| Kafka

    Kafka -->|Consume access events| Analytics
    Analytics --> MongoDB

    Gateway -->|Proxy HTTP requests| Upstream
```

## Modules and documentation

The repository contains six Maven modules: three runnable Spring Boot services and three reusable JAR libraries. 
Each module has its own detailed documentation.

### Microservices

| Module | Port | Responsibility |
|---|---:|---|
| [API Management Service](./api-management-service/README.md) | 8081 | Control plane: organizations, users, JWT issuance, routes, policies, configuration versions and audit records |
| [Smart Gateway Service](./smart-gateway-service/README.md) | 8080 | Data plane: authentication, tenant-scoped routing, traffic policies, upstream forwarding and access events |
| [Analytics Service](./analytics-service/README.md) | 8082 | Analytics plane: event ingestion, MongoDB storage, tenant-aware queries and latency reporting |

### Shared libraries

| Module | Responsibility |
|---|---|
| [Gatekeeper Contracts](./gatekeeper-contracts/README.md) | Shared event contracts, timing models, security roles, JWT claims and audiences |
| [Gatekeeper Web](./gatekeeper-web/README.md) | Centralized exception handling, standard API error DTOs and servlet auto-configuration |
| [Gatekeeper Security](./gatekeeper-security/README.md) | Shared JWT validation, authenticated identity, security configuration and instrumentation |

```mermaid
---
config:
  layout: dagre
  flowchart:
    nodeSpacing: 60
    rankSpacing: 80
    curve: linear
---
flowchart TB
    M["API Management Service"]
    G["Smart Gateway Service"]
    A["Analytics Service"]

    S["Gatekeeper Security"]
    W["Gatekeeper Web"]
    C["Gatekeeper Contracts"]

    M --> S
    G --> S
    A --> S

    M --> W
    G --> W
    A --> W

    M --> C
    G --> C
    A --> C

    S --> W
    S --> C
```

## Implemented capabilities

### API management

- Organization lifecycle and tenant administrator management.
- BCrypt password verification and RS256 JWT issuance.
- Tenant-scoped route configuration, target URLs, allowed methods, rate limits, timeouts, idempotency and header rules.
- Configuration version history and audit records.
- MySQL persistence with Flyway migrations and Hibernate schema validation.
- Kafka configuration notifications after database commit.

### Runtime gateway

- Stateless JWT authentication and role-based authorization.
- Active, tenant-scoped route matching with path specificity ordering.
- Dynamic route loading and Kafka-triggered configuration refresh.
- Redis-backed fixed-window rate limiting scoped by organization, route and authenticated username.
- Redis-backed idempotency reservations, request fingerprinting, response replay and conflict detection.
- Upstream HTTP forwarding, configurable timeouts and method validation.
- Request and response header transformations and correlation IDs.
- Asynchronous access-event publication, including security and policy outcomes.

### Analytics and observability

- Kafka event consumption, validation, duplicate-event handling, retry and dead-letter processing.
- MongoDB event storage, query indexes and TTL-based retention (30 days by default).
- Traffic counts, success/error rates, throughput, HTTP status and gateway outcome distributions.
- Authentication outcomes, rate-limit and idempotency statistics.
- Stage-level latency statistics and percentiles, including JWT authentication and HTTP authorization.
- Tenant-aware filtering and cross-organization queries for authorized super administrators.

## Security model

The management service issues signed JWTs; resource servers validate them using the RSA public key. 
The private signing key belongs only to the management service. 
Shared validation checks the signature, issuer, audience, timestamps, token lifetime and required identity claims.

| Role | Management | Gateway | Analytics |
|---|---|---|---|
| `SUPER_ADMIN` | Platform administration | Not permitted | Cross-organization analytics |
| `ORGANIZATION_ADMIN` | Own organization | Own organization's routes | Own organization's analytics |
| `GATEWAY_SERVICE` | Gateway configuration API | Not permitted | Not permitted |

Tenant identity comes from the verified JWT, not a client-supplied organization header. 
Authentication failures and access denials use the shared API error format while preserving bearer challenge handling. 
See [Gatekeeper Security](./gatekeeper-security/README.md) for configuration and integration details.

## Request lifecycle

```mermaid
---
config:
  layout: elk
  flowchart:
    nodeSpacing: 50
    rankSpacing: 60
    curve: linear
---
flowchart TB
    R([Incoming API Request])

    subgraph Entry["Request Entry"]
        direction LR
        F["Analytics Filter<br/>Correlation ID"] --> S{"Authentication<br/>and Authorization"}
    end

    subgraph Routing["Routing and Policies"]
        direction LR
        T{"Tenant-scoped<br/>Route Matching"} -->|Found| P{"Method Validation<br/>and Rate Limiting"}
    end

    subgraph Processing["Request Processing"]
        direction LR
        I{"Request Preparation<br/>and Idempotency"}
        U["Upstream HTTP Service"]
        O["Response"]

        I -->|Forward| U
        I -->|Replay| O
        U --> O
    end

    E["Error Response"]

    subgraph Observability["Analytics"]
        direction LR
        A["Finalize Analytics"] --> K["Publish Access Event<br/>to Kafka"]
    end

    R --> F
    S -->|Allowed| T
    P -->|Allowed| I

    S -->|Rejected| E
    T -->|No route| E
    P -->|Policy rejection| E
    I -->|Conflict| E

    O --> A
    E --> A
```

The analytics filter runs before security so rejected requests can also be observed. 
Verified organization identity is recorded before route matching; an authenticated unmatched request can therefore belong 
to an organization without belonging to a route. Unauthenticated requests are not attributed to an unverified tenant. 
Authentication and HTTP authorization durations are measured separately from gateway service execution.

## Event-driven communication

| Default Kafka topic | Producer | Consumer | Purpose |
|---|---|---|---|
| `gateway-configuration-events` | Management | Gateway | Notify gateways of configuration changes |
| `gateway-analytics-events` | Gateway | Analytics | Deliver request access events and timing data |

The management service remains the source of truth for route configuration. 
Kafka notifications trigger configuration refreshes. 
Analytics events use shared contracts to keep producers and consumers aligned.

## Technology stack

| Technology | Purpose |
|---|---|
| Java 25 | Backend development |
| Spring Boot 4.1.1 / Spring MVC | Servlet-based services and REST APIs |
| Spring Security | JWT authentication and authorization |
| Spring Data JPA / Hibernate | Management persistence |
| MySQL / Flyway | Relational storage and migrations |
| Apache Kafka | Asynchronous configuration and analytics events |
| Redis | Rate limiting and idempotency |
| MongoDB | Analytics storage and aggregation |
| Spring AOP | Analytics query authorization and validation |
| Maven | Module builds and dependency management |
| JUnit / Mockito / MockMvc | Automated testing |

## Repository structure

```text
gatekeeper/
├── api-management-service/
│   ├── pom.xml
│   └── README.md
├── smart-gateway-service/
│   ├── pom.xml
│   └── README.md
├── analytics-service/
│   ├── pom.xml
│   └── README.md
├── gatekeeper-contracts/
│   ├── pom.xml
│   └── README.md
├── gatekeeper-web/
│   ├── pom.xml
│   └── README.md
├── gatekeeper-security/
│   ├── pom.xml
│   └── README.md
├── .gitignore
└── README.md
```

## Getting started

### Prerequisites

- JDK 25 and Maven.
- Running MySQL, Redis, Kafka and MongoDB instances.
- RSA signing and verification keys, management account configuration and gateway service credentials.
- An upstream HTTP service and configured route for proxy testing.

### 1. Install shared libraries

Run from the repository root. The current repository uses separate module POMs rather than a root Maven reactor.

```bash
mvn -f gatekeeper-contracts/pom.xml clean install
mvn -f gatekeeper-web/pom.xml clean install
mvn -f gatekeeper-security/pom.xml clean install
```

### 2. Configure services

| Service | Main configuration requirements |
|---|---|
| [Management](./api-management-service/README.md#environment-configuration) | MySQL URL and credentials, seed password hashes, RSA private/public keys, Kafka |
| [Gateway](./smart-gateway-service/README.md#environment-configuration) | Management URL and gateway credentials, instance ID, RSA public key, Redis, Kafka |
| [Analytics](./analytics-service/README.md#environment-configuration) | MongoDB URI, RSA public key, Kafka, analytics API activation |

Use consistent JWT issuer, key pair and Kafka topic settings across services. For a single-broker development environment, configure compatible topic replication and minimum in-sync replica settings; the gateway and analytics module documentation describes their local profiles. Do not commit credentials or private keys.

### 3. Start the services

Run each command in a separate terminal with its required environment variables. 
Start management first, then gateway and analytics once their dependencies are available.

```bash
mvn -f api-management-service/pom.xml spring-boot:run
```

```bash
mvn -f smart-gateway-service/pom.xml spring-boot:run
```

```bash
mvn -f analytics-service/pom.xml spring-boot:run
```

Enable the analytics query API using `GATEKEEPER_ANALYTICS_API_ENABLED=true` or its local profile.

### 4. Verify health

```bash
curl http://localhost:8081/health
curl http://localhost:8080/health
curl http://localhost:8082/health
```

For login, route configuration, proxy requests and analytics query examples, refer to the respective module READMEs.

## Testing

After installing the shared libraries and configuring the required infrastructure:

```bash
mvn -f gatekeeper-security/pom.xml clean test
mvn -f api-management-service/pom.xml clean test
mvn -f smart-gateway-service/pom.xml clean test
mvn -f analytics-service/pom.xml clean test
```

Tests cover JWT validation, security instrumentation, gateway access rules, tenant-scoped routing, gateway orchestration 
and analytics controllers and queries. Application-context tests require appropriate infrastructure configuration. 
Supply terminal Maven runs with the same environment variables as IDE runs, preferably using isolated test databases.

The management module currently has an application-context smoke test rather than dedicated business-logic tests. 
Skipping that test temporarily does not establish runtime correctness.

## Current limitations and future work

- Configuration notifications are published after commit, not through a durable transactional outbox; database commits and Kafka delivery are not atomic.
- Gateway analytics publication is asynchronous and is not a durable request-event outbox.
- Redis-backed idempotency does not guarantee exactly-once upstream side effects across failures.
- Expand management business-logic tests and infrastructure-backed integration testing.
- Continue production hardening, deployment automation, containerization, CI/CD and operational monitoring.

## Engineering principles

GateKeeper emphasizes clear service boundaries, reusable shared modules, explicit authorization, tenant isolation, 
consistent error handling, maintainable abstractions, observable request processing and incremental automated testing.

## License

A license has not yet been selected. Until one is added, all rights remain with the copyright holder.