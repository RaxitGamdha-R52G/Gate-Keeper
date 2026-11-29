package tech.raxit.gatekeeper.gateway.service;

import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import tech.raxit.gatekeeper.contracts.analytics.GatewayOutcome;
import tech.raxit.gatekeeper.contracts.security.GatekeeperRoles;
import tech.raxit.gatekeeper.gateway.analytics.AnalyticsStage;
import tech.raxit.gatekeeper.gateway.analytics.GatewayAnalyticsContext;
import tech.raxit.gatekeeper.gateway.analytics.GatewayOutcomeMapper;
import tech.raxit.gatekeeper.gateway.client.TargetApiClient;
import tech.raxit.gatekeeper.gateway.dto.GatewayRoute;
import tech.raxit.gatekeeper.gateway.exception.GatewayPolicyException;
import tech.raxit.gatekeeper.gateway.model.CompiledRoute;
import tech.raxit.gatekeeper.gateway.model.IdempotencyResult;
import tech.raxit.gatekeeper.gateway.model.RateLimitResult;
import tech.raxit.gatekeeper.gateway.util.CorrelationIdUtils;
import tech.raxit.gatekeeper.security.identity.CurrentIdentity;
import tech.raxit.gatekeeper.web.dto.response.ExceptionResponseDto;
import tech.raxit.gatekeeper.web.exception.ExceptionResponseFactory;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.net.URI;
import java.util.concurrent.TimeUnit;

@Slf4j
@Service
@RequiredArgsConstructor
@PreAuthorize("hasRole('" + GatekeeperRoles.ORGANIZATION_ADMIN + "')")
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
    private final CurrentIdentity currentIdentity;

    @Value("${gateway.instance-id}")
    private String gatewayInstanceId;

    public ResponseEntity<byte[]> handle(
            HttpServletRequest request
    ) {
        long startedAt = System.nanoTime();

        Long organizationId =
                currentIdentity.getRequiredOrganizationId();

        GatewayAnalyticsContext context =
                getOrCreateAnalyticsContext(request);

        String correlationId = context.getCorrelationId();

        int statusCode = HttpStatus.INTERNAL_SERVER_ERROR.value();

        HttpHeaders policyHeaders = new HttpHeaders();

        context.setOutcome(GatewayOutcome.INTERNAL_ERROR);

        try {
            // 1. Find matching route
            CompiledRoute compiledRoute;

            try (var ignored = context.startTimer(
                    AnalyticsStage.ROUTE_MATCHING
            )) {
                compiledRoute = routeRegistry
                        .find(
                                organizationId,
                                request.getRequestURI()
                        )
                        .orElseThrow(() ->
                                new GatewayPolicyException(
                                        HttpStatus.NOT_FOUND,
                                        "No active route matches the request",
                                        "ROUTE_NOT_FOUND"
                                )
                        );
            }

            GatewayRoute route =
                    compiledRoute.getGatewayRoute();

            context.recordRoute(route);

            // 2. Validate HTTP method
            try (var ignored = context.startTimer(
                    AnalyticsStage.METHOD_VALIDATION
            )) {
                if (!route.getAllowedMethods().contains(request.getMethod())) {
                    policyHeaders.set(
                            HttpHeaders.ALLOW,
                            String.join(
                                    ", ",
                                    route.getAllowedMethods()
                            )
                    );

                    throw new GatewayPolicyException(
                            HttpStatus.METHOD_NOT_ALLOWED,
                            "HTTP method is not allowed for this route",
                            "METHOD_NOT_ALLOWED"
                    );
                }
            }

            // 3. Check rate limit
            RateLimitResult rateLimit;

            try (var ignored = context.startTimer(
                    AnalyticsStage.RATE_LIMIT
            )) {
                rateLimit = rateLimitService.check(route);
            }

            if (rateLimit.getLimit() > 0) {
                context.setRateLimitLimit(
                        rateLimit.getLimit()
                );

                context.setRateLimitRemaining(
                        rateLimit.getRemaining()
                );
            }

            policyHeaders.putAll(
                    rateLimitHeaders(rateLimit)
            );

            if (!rateLimit.isAllowed()) {
                context.setRateLimited(true);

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
            byte[] requestBody;

            try (var ignored = context.startTimer(
                    AnalyticsStage.REQUEST_BODY_READ
            )) {
                requestBody = readRequestBody(request);
            }

            context.setRequestSizeBytes(
                    (long) requestBody.length
            );

            // 5. Resolve downstream target URL
            URI targetUri;

            try (var ignored = context.startTimer(
                    AnalyticsStage.TARGET_RESOLUTION
            )) {
                targetUri = targetUrlResolver.resolve(
                        compiledRoute,
                        request
                );
            }

            // 6. Prepare downstream request headers
            HttpHeaders requestHeaders;

            try (var ignored = context.startTimer(
                    AnalyticsStage.REQUEST_HEADER_TRANSFORMATION
            )) {
                requestHeaders =
                        headerRuleService.requestHeaders(
                                request,
                                route,
                                correlationId
                        );
            }

            // 7. Check idempotency
            IdempotencyResult idempotency = null;

            if (route.isIdempotencyEnabled() && "POST".equals(request.getMethod())) {

                try (var ignored = context.startTimer(
                        AnalyticsStage.IDEMPOTENCY_LOOKUP
                )) {
                    idempotency = idempotencyService.begin(
                            route,
                            request,
                            requestBody
                    );
                }

                if (idempotency.isReplay()) {
                    context.setIdempotencyReplay(true);

                    context.setOutcome(
                            GatewayOutcome.IDEMPOTENCY_REPLAY
                    );

                    ResponseEntity<byte[]> cachedResponse =
                            idempotency.cachedResponse();

                    policyHeaders.set(
                            "X-Idempotency-Replayed",
                            "true"
                    );

                    ResponseEntity<byte[]> response =
                            buildResponse(
                                    cachedResponse,
                                    route,
                                    policyHeaders,
                                    correlationId,
                                    context
                            );

                    statusCode =
                            response.getStatusCode().value();

                    recordResponseSize(context, response);

                    return response;
                }
            }

            // 8. Forward request to target service
            ResponseEntity<byte[]> targetResponse;

            try (var ignored = context.startTimer(
                    AnalyticsStage.UPSTREAM
            )) {
                context.setForwardingAttempted(true);

                targetResponse = targetApiClient.forward(
                        targetUri,
                        request.getMethod(),
                        requestHeaders,
                        requestBody,
                        route.getResponseTimeoutMs()
                );
            }

            context.setUpstreamResponseReceived(true);

            context.setUpstreamStatusCode(
                    targetResponse.getStatusCode().value()
            );

            // 9. Store original downstream response
            if (idempotency != null) {

                try (var ignored = context.startTimer(
                        AnalyticsStage.IDEMPOTENCY_COMPLETION
                )) {
                    idempotencyService.complete(
                            idempotency,
                            targetResponse
                    );
                }
            }


            // 10. Prepare final response
            context.setOutcome(
                    targetResponse.getStatusCode().isError()
                            ? GatewayOutcome.TARGET_HTTP_ERROR
                            : GatewayOutcome.SUCCESS
            );

            ResponseEntity<byte[]> response =
                    buildResponse(
                            targetResponse,
                            route,
                            policyHeaders,
                            correlationId,
                            context
                    );

            statusCode =
                    response.getStatusCode().value();

            recordResponseSize(context, response);

            return response;

        } catch (GatewayPolicyException exception) {

            context.setOutcome(
                    GatewayOutcomeMapper.from(
                            exception.getOutcome()
                    )
            );

            statusCode = exception.getStatus().value();

            return error(
                    exception.getStatus(),
                    exception.getMessage(),
                    correlationId,
                    policyHeaders,
                    context,
                    request.getRequestURI()
            );

        } catch (IOException exception) {

            context.setOutcome(
                    GatewayOutcome.REQUEST_READ_ERROR
            );

            statusCode =
                    HttpStatus.BAD_REQUEST.value();

            return error(
                    HttpStatus.BAD_REQUEST,
                    "Unable to read request body",
                    correlationId,
                    policyHeaders,
                    context,
                    request.getRequestURI()
            );

        } catch (Exception exception) {

            context.setOutcome(
                    GatewayOutcome.INTERNAL_ERROR
            );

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
                    policyHeaders,
                    context,
                    request.getRequestURI()
            );

        } finally {

            // Record overall GatewayService execution time
            context.recordDuration(
                    AnalyticsStage.GATEWAY,
                    startedAt
            );

            long durationMs =
                    TimeUnit.NANOSECONDS.toMillis(
                            context.getDuration(
                                    AnalyticsStage.GATEWAY
                            )
                    );

            log.info(
                    """
                            Gateway request processed: \
                            correlationId={}, \
                            organizationId={}, \
                            routeId={}, \
                            method={}, \
                            status={}, \
                            outcome={}, \
                            rateLimited={}, \
                            idempotencyReplay={}, \
                            forwardingAttempted={}, \
                            upstreamStatus={}, \
                            durationMs={}
                            """,
                    correlationId,
                    context.getOrganizationId(),
                    context.getRouteId(),
                    request.getMethod(),
                    statusCode,
                    context.getOutcome(),
                    context.isRateLimited(),
                    context.isIdempotencyReplay(),
                    context.isForwardingAttempted(),
                    context.getUpstreamStatusCode(),
                    durationMs
            );
        }
    }

    private GatewayAnalyticsContext getOrCreateAnalyticsContext(HttpServletRequest request) {
        GatewayAnalyticsContext context = GatewayAnalyticsContext.get(request);

        if (context != null) {
            return context;
        }

        context = new GatewayAnalyticsContext(
                request,
                CorrelationIdUtils.resolve(request),
                gatewayInstanceId
        );

        GatewayAnalyticsContext.attach(
                request,
                context
        );

        return context;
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
            String correlationId,
            GatewayAnalyticsContext context
    ) {
        HttpHeaders headers;

        try (var ignored = context.startTimer(
                AnalyticsStage.RESPONSE_HEADER_TRANSFORMATION
        )) {
            headers = headerRuleService.responseHeaders(
                    targetResponse.getHeaders(),
                    route
            );

            policyHeaders.forEach(headers::put);

            headers.set(
                    "X-Correlation-ID",
                    correlationId
            );
        }

        return ResponseEntity
                .status(targetResponse.getStatusCode())
                .headers(headers)
                .body(targetResponse.getBody());
    }

    private void recordResponseSize(
            GatewayAnalyticsContext context,
            ResponseEntity<byte[]> response
    ) {
        byte[] body = response.getBody();

        context.setResponseSizeBytes(
                body == null ? 0L : (long) body.length
        );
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

    private ResponseEntity<byte[]> error(
            HttpStatus status,
            String message,
            String correlationId,
            HttpHeaders additionalHeaders,
            GatewayAnalyticsContext context,
            String requestURI
    ) {
        ExceptionResponseDto response =
                ExceptionResponseFactory.create(
                        status,
                        message,
                        requestURI
                );

        HttpHeaders headers = new HttpHeaders();

        if (additionalHeaders != null) {
            headers.putAll(additionalHeaders);
        }

        headers.setContentType(MediaType.APPLICATION_JSON);

        headers.set("X-Correlation-ID", correlationId);

        byte[] body = objectMapper.writeValueAsBytes(response);

        context.setResponseSizeBytes((long) body.length);

        return ResponseEntity
                .status(status)
                .headers(headers)
                .body(body);
    }
}