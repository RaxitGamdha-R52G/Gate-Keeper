package tech.raxit.gatekeeper.gateway.service;

import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import tech.raxit.gatekeeper.gateway.client.TargetApiClient;
import tech.raxit.gatekeeper.gateway.dto.GatewayErrorResponse;
import tech.raxit.gatekeeper.gateway.dto.GatewayRoute;
import tech.raxit.gatekeeper.gateway.exception.GatewayPolicyException;
import tech.raxit.gatekeeper.gateway.model.CompiledRoute;
import tech.raxit.gatekeeper.gateway.model.IdempotencyResult;
import tech.raxit.gatekeeper.gateway.model.RateLimitResult;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.net.URI;
import java.time.LocalDateTime;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

@Slf4j
@Service
@RequiredArgsConstructor
public class GatewayService {

    private static final int MAX_REQUEST_BODY_SIZE =
            10 * 1024 * 1024;

    private final RouteRegistry routeRegistry;
    private final ObjectMapper objectMapper;
    private final RateLimitService rateLimitService;
    private final IdempotencyService idempotencyService;
    private final HeaderRuleService headerRuleService;
    private final TargetUrlResolver targetUrlResolver;
    private final TargetApiClient targetApiClient;

    public ResponseEntity<byte[]> handle(
            HttpServletRequest request
    ) {
        long startedAt = System.nanoTime();

        String outcome = "TARGET_ERROR";
        int statusCode = HttpStatus.INTERNAL_SERVER_ERROR.value();

        boolean rateLimited = false;
        boolean idempotencyReplay = false;

        String routeId = null;

        HttpHeaders policyHeaders = new HttpHeaders();

        String correlationId = getId(request);

        try {

            // 1. Find matching route

            CompiledRoute compiledRoute = routeRegistry
                    .find(request.getRequestURI())
                    .orElseThrow(() ->
                            new GatewayPolicyException(
                                    HttpStatus.NOT_FOUND,
                                    "No active route matches the request",
                                    "ROUTE_NOT_FOUND"
                            )
                    );

            GatewayRoute route =
                    compiledRoute.getGatewayRoute();

            routeId = route.getRouteId();

            // 2. Validate HTTP method

            if (!route.getAllowedMethods()
                    .contains(request.getMethod())) {

                policyHeaders.set(
                        HttpHeaders.ALLOW,
                        String.join(", ", route.getAllowedMethods())
                );

                throw new GatewayPolicyException(
                        HttpStatus.METHOD_NOT_ALLOWED,
                        "HTTP method is not allowed for this route",
                        "METHOD_NOT_ALLOWED"
                );
            }

            // 3. Check rate limit

            RateLimitResult rateLimit =
                    rateLimitService.check(
                            route,
                            request.getRemoteAddr()
                    );

            policyHeaders.putAll(
                    rateLimitHeaders(rateLimit)
            );

            if (!rateLimit.isAllowed()) {

                rateLimited = true;

                policyHeaders.set(
                        HttpHeaders.RETRY_AFTER,
                        String.valueOf(
                                rateLimit.getRetryAfterSeconds()
                        )
                );

                throw new GatewayPolicyException(
                        HttpStatus.TOO_MANY_REQUESTS,
                        "Rate limit exceeded",
                        "RATE_LIMITED"
                );
            }

            // 4. Read request body

            byte[] requestBody = readRequestBody(request);

            // 5. Prepare downstream request

            URI targetUri = targetUrlResolver.resolve(
                    compiledRoute,
                    request
            );

            HttpHeaders requestHeaders =
                    headerRuleService.requestHeaders(
                            request,
                            route,
                            correlationId
                    );

            // 6. Check idempotency

            IdempotencyResult idempotency = null;

            if (route.isIdempotencyEnabled()
                    && "POST".equals(request.getMethod())) {

                idempotency = idempotencyService.begin(
                        route,
                        request,
                        requestBody
                );

                if (idempotency.isReplay()) {

                    idempotencyReplay = true;
                    outcome = "IDEMPOTENCY_REPLAY";

                    ResponseEntity<byte[]> cachedResponse =
                            idempotency.cachedResponse();

                    statusCode =
                            cachedResponse.getStatusCode().value();

                    policyHeaders.set(
                            "X-Idempotency-Replayed",
                            "true"
                    );

                    return buildResponse(
                            cachedResponse,
                            route,
                            policyHeaders,
                            correlationId
                    );
                }
            }

            // 7. Forward request to target service

            ResponseEntity<byte[]> targetResponse =
                    targetApiClient.forward(
                            targetUri,
                            request.getMethod(),
                            requestHeaders,
                            requestBody,
                            route.getResponseTimeoutMs()
                    );

            // 8. Store original downstream response

            if (idempotency != null) {

                idempotencyService.complete(
                        idempotency,
                        targetResponse
                );
            }

            // 9. Prepare final response

            statusCode =
                    targetResponse.getStatusCode().value();

            outcome = targetResponse.getStatusCode()
                    .isError()
                    ? "TARGET_HTTP_ERROR"
                    : "SUCCESS";

            return buildResponse(
                    targetResponse,
                    route,
                    policyHeaders,
                    correlationId
            );

        } catch (GatewayPolicyException exception) {

            outcome = exception.getOutcome();
            statusCode = exception.getStatus().value();

            return error(
                    exception.getStatus(),
                    exception.getMessage(),
                    correlationId,
                    policyHeaders
            );

        } catch (IOException exception) {

            outcome = "REQUEST_READ_ERROR";
            statusCode = HttpStatus.BAD_REQUEST.value();

            return error(
                    HttpStatus.BAD_REQUEST,
                    "Unable to read request body",
                    correlationId,
                    policyHeaders
            );

        } catch (Exception exception) {

            outcome = "INTERNAL_ERROR";

            statusCode =
                    HttpStatus.INTERNAL_SERVER_ERROR.value();

            log.error(
                    "Unexpected gateway error. correlationId={}",
                    correlationId,
                    exception
            );

            return error(
                    HttpStatus.INTERNAL_SERVER_ERROR,
                    "An unexpected gateway error occurred",
                    correlationId,
                    policyHeaders
            );

        } finally {

            long durationMs = TimeUnit.NANOSECONDS.toMillis(
                    System.nanoTime() - startedAt
            );

            log.info(
                    """
                    Gateway request completed: \
                    correlationId={}, \
                    routeId={}, \
                    method={}, \
                    path={}, \
                    status={}, \
                    outcome={}, \
                    rateLimited={}, \
                    idempotencyReplay={}, \
                    durationMs={}
                    """,
                    correlationId,
                    routeId,
                    request.getMethod(),
                    request.getRequestURI(),
                    statusCode,
                    outcome,
                    rateLimited,
                    idempotencyReplay,
                    durationMs
            );
        }
    }

    private byte[] readRequestBody(
            HttpServletRequest request
    ) throws IOException {

        if (request.getContentLengthLong()
                > MAX_REQUEST_BODY_SIZE) {

            throw requestTooLarge();
        }

        byte[] body = request.getInputStream()
                .readNBytes(MAX_REQUEST_BODY_SIZE + 1);

        if (body.length > MAX_REQUEST_BODY_SIZE) {
            throw requestTooLarge();
        }

        return body;
    }

    private GatewayPolicyException requestTooLarge() {
        return new GatewayPolicyException(
                HttpStatus.PAYLOAD_TOO_LARGE,
                "Request body exceeds the maximum allowed size",
                "REQUEST_TOO_LARGE"
        );
    }

    private ResponseEntity<byte[]> buildResponse(
            ResponseEntity<byte[]> targetResponse,
            GatewayRoute route,
            HttpHeaders policyHeaders,
            String correlationId
    ) {
        HttpHeaders headers =
                headerRuleService.responseHeaders(
                        targetResponse.getHeaders(),
                        route
                );

        policyHeaders.forEach(headers::put);

        headers.set("X-Correlation-ID", correlationId);

        return ResponseEntity
                .status(targetResponse.getStatusCode())
                .headers(headers)
                .body(targetResponse.getBody());
    }

    private HttpHeaders rateLimitHeaders(
            RateLimitResult result
    ) {
        HttpHeaders headers = new HttpHeaders();

        if (result.getLimit() > 0) {

            headers.set(
                    "X-RateLimit-Limit",
                    String.valueOf(result.getLimit())
            );

            headers.set(
                    "X-RateLimit-Remaining",
                    String.valueOf(result.getRemaining())
            );
        }

        return headers;
    }

    private String getId(HttpServletRequest request) {

        String correlationId =
                request.getHeader("X-Correlation-ID");

        if (correlationId == null
                || !correlationId.matches("[A-Za-z0-9._-]{1,128}")) {

            return UUID.randomUUID().toString();
        }

        return correlationId;
    }

    private ResponseEntity<byte[]> error(
            HttpStatus status,
            String message,
            String correlationId,
            HttpHeaders additionalHeaders
    ) {
        GatewayErrorResponse response =
                new GatewayErrorResponse(
                        status.value(),
                        message,
                        correlationId,
                        LocalDateTime.now()
                );

        HttpHeaders headers = new HttpHeaders();

        if (additionalHeaders != null) {
            headers.putAll(additionalHeaders);
        }

        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set("X-Correlation-ID", correlationId);

        return ResponseEntity
                .status(status)
                .headers(headers)
                .body(objectMapper.writeValueAsBytes(response));
    }
}