# Gatekeeper Web

Shared servlet web error-handling library for consistent API error responses across Gatekeeper services. 
It is a Maven JAR, not a standalone application.

## Components

| Type | Responsibility |
|---|---|
| `WebAutoConfiguration` | Imports the global handler for servlet web applications |
| `ApiException` | Application exception carrying an HTTP status and message |
| `GlobalExceptionHandler` | Central MVC exception translation |
| `ExceptionResponseFactory` | Shared construction of error response DTOs |
| `ExceptionResponseDto` | Standard error fields |
| `ValidationExceptionResponseDto` | Adds `fieldErrors` for validation failures |

## Usage

```java
import org.springframework.http.HttpStatus;
import tech.raxit.gatekeeper.web.exception.ApiException;

throw new ApiException(HttpStatus.NOT_FOUND, "Route not found");
```

Example response:

```json
{
  "timestamp": "2026-11-30T10:00:00Z",
  "status": 404,
  "error": "Not Found",
  "message": "Route not found",
  "path": "/api/tenant/routes/42"
}
```

The handler extends `ResponseEntityExceptionHandler` and handles MVC validation, malformed requests, parameter type mismatches, 
authentication and access-denied exceptions, query timeouts, data-access failures and unexpected exceptions. 
Authentication failures map to 401, access denial to 403, query timeout to 503 and unexpected failures to 500. 
The shared security module delegates filter-level security errors to the MVC exception resolver; 
controller advice alone does not automatically handle security filter failures.

Auto-configuration is registered through Spring Boot's `AutoConfiguration.imports`. 
No service-specific configuration or server port is required. 
Avoid duplicating global exception handlers in consuming modules.

## Maven usage

Java 25 and Maven are required. From the repository root:

```bash
mvn -f gatekeeper-web/pom.xml clean install
```

Add to the consuming module's `pom.xml`:

```xml
<dependency>
    <groupId>tech.raxit.gatekeeper</groupId>
    <artifactId>gatekeeper-web</artifactId>
    <version>0.0.1-SNAPSHOT</version>
</dependency>
```