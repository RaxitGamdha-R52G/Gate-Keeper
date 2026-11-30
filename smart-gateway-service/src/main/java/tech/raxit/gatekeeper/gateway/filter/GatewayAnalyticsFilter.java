package tech.raxit.gatekeeper.gateway.filter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.Ordered;
import org.springframework.web.filter.OncePerRequestFilter;
import tech.raxit.gatekeeper.contracts.analytics.GatewayAnalyticsEvent;
import tech.raxit.gatekeeper.contracts.analytics.GatewayOutcome;
import tech.raxit.gatekeeper.gateway.analytics.GatewayAnalyticsContext;
import tech.raxit.gatekeeper.gateway.analytics.GatewayAnalyticsPublisher;
import tech.raxit.gatekeeper.gateway.util.CorrelationIdUtils;

import java.io.IOException;
import java.util.concurrent.TimeUnit;

@Slf4j
public class GatewayAnalyticsFilter extends OncePerRequestFilter implements Ordered {

    public static final int ORDER =
            Ordered.HIGHEST_PRECEDENCE + 10;

    @Override
    public int getOrder() {
        return ORDER;
    }

    private final String gatewayInstanceId;
    private final GatewayAnalyticsPublisher analyticsPublisher;

    public GatewayAnalyticsFilter(
            String gatewayInstanceId,
            GatewayAnalyticsPublisher analyticsPublisher
    ) {
        this.gatewayInstanceId = gatewayInstanceId;
        this.analyticsPublisher = analyticsPublisher;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI();
        String contextPath = request.getContextPath();

        if (!contextPath.isEmpty()) {
            path = path.substring(contextPath.length());
        }

        return path.equals("/health") || path.equals("/actuator") || path.startsWith("/actuator/");
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {

        // 1. Resolve correlation ID
        String correlationId = CorrelationIdUtils.resolve(request);

        // 2. Create request-specific analytics context
        GatewayAnalyticsContext context =
                new GatewayAnalyticsContext(
                        request,
                        correlationId,
                        gatewayInstanceId
                );

        // 3. Attach context to the servlet request
        GatewayAnalyticsContext.attach(
                request,
                context
        );

        // 4. Set correlation ID before security executes
        response.setHeader(
                CorrelationIdUtils.HEADER_NAME,
                correlationId
        );

        boolean processingFailed = false;

        try {
            // 5. Execute the remaining filter chain
            filterChain.doFilter(
                    request,
                    response
            );
        } catch (IOException | ServletException | RuntimeException exception) {
            processingFailed = true;

            context.setOutcome(
                    GatewayOutcome.INTERNAL_ERROR
            );

            throw exception;
        } finally {
            // 6. Finalize analytics for synchronous requests
            if (request.isAsyncStarted()) {
                log.warn(
                        """
                                Async request analytics not supported: \
                                correlationId={}
                                """,
                        correlationId
                );
            } else {
                finalizeAnalytics(
                        context,
                        response,
                        processingFailed
                );
            }
        }
    }

    private void finalizeAnalytics(
            GatewayAnalyticsContext context,
            HttpServletResponse response,
            boolean processingFailed
    ) {
        try {
            int statusCode = response.getStatus();

            if (processingFailed && !response.isCommitted() && statusCode < 400) {
                statusCode = HttpServletResponse.SC_INTERNAL_SERVER_ERROR;
            }

            // Resolve outcomes for requests that did not
            // complete through GatewayService
            resolveOutcome(
                    context,
                    statusCode
            );

            // Create immutable analytics event
            GatewayAnalyticsEvent event =
                    context.complete(statusCode);

            // Kafka publication
            analyticsPublisher.publish(event);

            log.info(
                    """
                            Analytics event finalized: \
                            eventId={}, \
                            correlationId={}, \
                            gatewayInstanceId={}, \
                            organizationId={}, \
                            routeId={}, \
                            method={}, \
                            status={}, \
                            outcome={}, \
                            totalDurationMs={}, \
                            gatewayDurationMs={}, \
                            upstreamDurationMs={}
                            """,
                    event.eventId(),
                    event.correlationId(),
                    event.gatewayInstanceId(),
                    event.organizationId(),
                    event.routeId(),
                    event.httpMethod(),
                    event.statusCode(),
                    event.outcome(),
                    toMillis(
                            event.timings().totalDurationNanos()
                    ),
                    toMillis(
                            event.timings().gatewayDurationNanos()
                    ),
                    toMillis(
                            event.timings().upstreamDurationNanos()
                    )
            );

            log.debug(
                    "Finalized analytics event: {}",
                    event
            );

        } catch (Exception exception) {
            // Analytics failures must not replace the
            // original gateway response.
            log.error(
                    """
                            Failed to finalize analytics event: \
                            correlationId={}
                            """,
                    context.getCorrelationId(),
                    exception
            );
        }
    }

    private void resolveOutcome(
            GatewayAnalyticsContext context,
            int statusCode
    ) {
        // Preserve outcomes already recorded by GatewayService
        // or by future security handlers.

        if (context.getOutcome() != GatewayOutcome.UNKNOWN) {
            return;
        }


        switch (statusCode) {
            case HttpServletResponse.SC_UNAUTHORIZED -> {
                context.setOutcome(
                        GatewayOutcome.AUTHENTICATION_REQUIRED
                );
            }

            case HttpServletResponse.SC_FORBIDDEN -> {
                context.setOutcome(
                        GatewayOutcome.ACCESS_DENIED
                );
            }

            case HttpServletResponse.SC_NOT_FOUND -> {
                context.setOutcome(
                        GatewayOutcome.ROUTE_NOT_FOUND
                );
            }

            case HttpServletResponse.SC_METHOD_NOT_ALLOWED -> {
                context.setOutcome(
                        GatewayOutcome.METHOD_NOT_ALLOWED
                );
            }

            default -> {
                if (statusCode >= 500) {
                    context.setOutcome(
                            GatewayOutcome.INTERNAL_ERROR
                    );

                } else if (statusCode >= 200 && statusCode < 400) {
                    context.setOutcome(
                            GatewayOutcome.SUCCESS
                    );
                }
            }
        }
    }

    private Long toMillis(Long nanos) {
        if (nanos == null) {
            return null;
        }

        return TimeUnit.NANOSECONDS.toMillis(nanos);
    }
}