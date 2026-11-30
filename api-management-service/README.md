# API Management Service

The control plane of Gatekeeper. Manages organizations, tenant administrators, route configurations and gateway policies, 
and issues signed JWTs for the other services.

**Port:** 8081 · **Stack:** Spring Boot 4.1.1, Java 25, Spring MVC, Spring Security, JPA/Hibernate, MySQL, Flyway, Kafka.

## Responsibilities

- Authenticate management users using BCrypt password verification and issue RS256 JWTs.
- Manage organization lifecycle and tenant administrator accounts.
- Maintain tenant-scoped routes, allowed HTTP methods, target URLs, rate limits, timeouts, idempotency and header rules.
- Store configuration versions and control-plane audit records.
- Expose active routes to authenticated gateway service accounts.
- Notify gateways of configuration changes through Kafka.

## Architecture

```mermaid
flowchart LR
    Client --> Controllers --> Services --> Repositories --> MySQL
    Services --> Events --> Kafka --> Gateway
    Services --> JWT[JWT encoder]
```

| Component | Responsibility |
|---|---|
| `AuthenticationService`, `JwtConfig` | Login and token signing |
| `TenantContext` | Resolve tenant identity and organization |
| `OrganizationService` | Organization and administrator management |
| `RouteService` | Route policies and configuration versions |
| `AuditService` | Control-plane audit records |
| `GatewayConfigurationEventService` | Publish application change events |
| `GatewayConfigurationKafkaPublisher` | Send Kafka notifications after transaction commit |

## API reference

All protected endpoints require `Authorization: Bearer <token>`.

| Method | Endpoint | Role |
|---|---|---|
| GET | `/health` | Public |
| POST | `/api/auth/login` | Public |
| GET, POST | `/api/platform/organizations` | SUPER_ADMIN |
| GET, PUT, DELETE | `/api/platform/organizations/{id}` | SUPER_ADMIN |
| PATCH | `/api/platform/organizations/{id}/status` | SUPER_ADMIN |
| GET, POST, PUT, DELETE | `/api/platform/organizations/{organizationId}/tenant-admin` | SUPER_ADMIN |
| GET, PUT | `/api/tenant/organization` | ORGANIZATION_ADMIN |
| GET, POST | `/api/tenant/routes` | ORGANIZATION_ADMIN |
| GET, PUT, DELETE | `/api/tenant/routes/{id}` | ORGANIZATION_ADMIN |
| PATCH | `/api/tenant/routes/{id}/status` | ORGANIZATION_ADMIN |
| GET | `/api/tenant/route-versions/{routeId}` | ORGANIZATION_ADMIN |
| GET | `/api/tenant/audit-records` | ORGANIZATION_ADMIN |
| GET | `/api/gateway/routes` | GATEWAY_SERVICE |

### Login

```bash
curl -X POST http://localhost:8081/api/auth/login \
  -H 'Content-Type: application/json' \
  -d '{"username":"YOUR_USERNAME","password":"YOUR_PASSWORD"}'
```

The response includes `token`, `tokenType`, `role` and `organizationId`. 
Organization administrators receive management, analytics and gateway audiences; 
super administrators receive management and analytics audiences; 
gateway service accounts receive the management audience.

## Persistence and configuration propagation

Flyway manages the schema and seed configuration; 
Hibernate validates the schema. 
Route and organization changes publish application events, which are sent to `gateway-configuration-events` after commit. 
The Kafka key combines organization ID and route ID (or `organization`). 
This is an after-commit notification mechanism, not a durable transactional outbox; 
database commit and Kafka delivery are not atomic.

## Security

The service owns the private signing key. 
Other services need only the public key. 
Shared JWT validation and error responses come from `gatekeeper-security` and `gatekeeper-web`. 
Tenant identity is derived from the authenticated JWT rather than client-supplied organization headers.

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
| `MYSQL_URL` | `spring.datasource.url` | Required |
| `MYSQL_USERNAME` | `spring.datasource.username` | Required |
| `MYSQL_PASSWORD` | `spring.datasource.password` | Required |
| `GATEKEEPER_SUPER_ADMIN_PASSWORD_HASH` | `spring.flyway.placeholders.super-admin-password-hash` | Required |
| `GATEKEEPER_GATEWAY_SERVICE_PASSWORD_HASH` | `spring.flyway.placeholders.gateway-service-password-hash` | Required |
| `GATEKEEPER_JWT_PRIVATE_KEY` | `security.jwt.private-key` | Required |
| `GATEKEEPER_JWT_PUBLIC_KEY` | `security.jwt.public-key` | Required |
| `GATEKEEPER_JWT_ISSUER` | `security.jwt.issuer` | `gatekeeper-api-management` |
| `GATEKEEPER_JWT_EXPIRATION_SECONDS` | `security.jwt.expiration-seconds` | `3600` |
| `GATEKEEPER_JWT_CLOCK_SKEW` | `security.jwt.clock-skew` | `30s` |
| `GATEKEEPER_JWT_MAX_TOKEN_LIFETIME` | `security.jwt.max-token-lifetime` | `1h` |
| `GATEKEEPER_CONFIGURATION_TOPIC` | `gateway.kafka.configuration-topic` | `gateway-configuration-events` |
| `GATEKEEPER_KAFKA_SERVERS` | `spring.kafka.bootstrap-servers` | `localhost:9092` |

## Build and run

From the repository root, after configuring the environment and starting the required infrastructure:

```bash
mvn -f api-management-service/pom.xml clean test
mvn -f api-management-service/pom.xml spring-boot:run
```

Environment variables configured in an IDE must also be supplied to terminal Maven runs. 
Do not commit credentials or private keys.

## Testing

`ApiManagementServiceApplicationTests` is an application-context smoke test requiring valid infrastructure configuration. 
To build temporarily without executing it, use `mvn -f api-management-service/pom.xml clean install -DskipTests`. 
This does not verify runtime behavior. 
Dedicated business-logic tests are not present in this snapshot.