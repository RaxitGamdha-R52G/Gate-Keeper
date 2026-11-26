package tech.raxit.gatekeeper.gateway.service;

import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import tech.raxit.gatekeeper.gateway.dto.GatewayRoute;
import tech.raxit.gatekeeper.gateway.exception.GatewayPolicyException;
import tech.raxit.gatekeeper.gateway.model.IdempotencyRecord;
import tech.raxit.gatekeeper.gateway.model.IdempotencyResult;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class IdempotencyService {

    private static final Duration PROCESSING_TTL =
            Duration.ofMinutes(10);

    private static final Duration RESPONSE_TTL =
            Duration.ofHours(24);

    private static final DefaultRedisScript<Long> COMPLETE_SCRIPT =
            new DefaultRedisScript<>(
                    """
                    if redis.call('GET', KEYS[1]) == ARGV[1] then
                        redis.call(
                            'SET', KEYS[1], ARGV[2],
                            'EX', ARGV[3]
                        )
                        return 1
                    end
                    return 0
                    """,
                    Long.class
            );

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;

    @Value("${gateway.security.local-testing:false}")
    private boolean localTesting;

    public IdempotencyResult begin(
            GatewayRoute route,
            HttpServletRequest request,
            byte[] body
    ) {
        String idempotencyKey =
                request.getHeader("Idempotency-Key");

        if (idempotencyKey == null
                || idempotencyKey.isBlank()
                || idempotencyKey.length() > 255) {

            throw new GatewayPolicyException(
                    HttpStatus.BAD_REQUEST,
                    "A valid Idempotency-Key header is required",
                    "IDEMPOTENCY_KEY_INVALID"
            );
        }

        if (request.getUserPrincipal() == null && !localTesting) {
            throw new GatewayPolicyException(
                    HttpStatus.UNAUTHORIZED,
                    "Authentication is required for idempotency",
                    "AUTHENTICATION_REQUIRED"
            );
        }

        String principal = request.getUserPrincipal() == null
                ? "local-test:" + request.getRemoteAddr() : "authenticated:" + request.getUserPrincipal().getName();

        String redisKey = "gateway:idempotency:%d:%s:%s:%s"
                .formatted(
                        route.getOrganizationId(),
                        route.getRouteId(),
                        hash(principal),
                        hash(idempotencyKey)
                );

        String fingerprint = fingerprint(request, body);

        IdempotencyRecord reservation = new IdempotencyRecord(
                "IN_PROGRESS",
                UUID.randomUUID().toString(),
                fingerprint,
                null,
                null,
                null
        );

        try {
            String reservationJson =
                    objectMapper.writeValueAsString(reservation);

            Boolean acquired = redisTemplate.opsForValue()
                    .setIfAbsent(
                            redisKey,
                            reservationJson,
                            PROCESSING_TTL
                    );

            if (Boolean.TRUE.equals(acquired)) {
                return new IdempotencyResult(
                        redisKey,
                        reservationJson,
                        fingerprint,
                        null
                );
            }

            String existingJson =
                    redisTemplate.opsForValue().get(redisKey);

            if (existingJson == null) {
                throw unavailable();
            }

            IdempotencyRecord existing =
                    objectMapper.readValue(
                            existingJson,
                            IdempotencyRecord.class
                    );

            if (!fingerprint.equals(existing.fingerprint())) {
                throw new GatewayPolicyException(
                        HttpStatus.CONFLICT,
                        "Idempotency key was used for a different request",
                        "IDEMPOTENCY_CONFLICT"
                );
            }

            if ("IN_PROGRESS".equals(existing.state())) {
                throw new GatewayPolicyException(
                        HttpStatus.CONFLICT,
                        "Request is already being processed",
                        "IDEMPOTENCY_IN_PROGRESS"
                );
            }

            if (!"COMPLETED".equals(existing.state())) {
                throw unavailable();
            }

            HttpHeaders headers = new HttpHeaders();

            existing.headers().forEach((name, values) ->
                    values.forEach(value ->
                            headers.add(name, value)
                    )
            );

            ResponseEntity<byte[]> cachedResponse =
                    ResponseEntity.status(existing.statusCode())
                            .headers(headers)
                            .body(existing.body());

            return new IdempotencyResult(
                    redisKey,
                    null,
                    fingerprint,
                    cachedResponse
            );

        } catch (GatewayPolicyException exception) {
            throw exception;
        } catch (Exception exception) {
            log.error("Idempotency Redis operation failed", exception);
            throw unavailable();
        }
    }

    public void complete(
            IdempotencyResult result,
            ResponseEntity<byte[]> response
    ) {
        Map<String, List<String>> headers =
                new LinkedHashMap<>();

        response.getHeaders().forEach((name, values) ->
                headers.put(name, new ArrayList<>(values))
        );

        IdempotencyRecord record = new IdempotencyRecord(
                "COMPLETED",
                null,
                result.fingerprint(),
                response.getStatusCode().value(),
                headers,
                response.getBody()
        );

        try {
            String json = objectMapper.writeValueAsString(record);

            Long updated = redisTemplate.execute(
                    COMPLETE_SCRIPT,
                    List.of(result.redisKey()),
                    result.reservation(),
                    json,
                    String.valueOf(RESPONSE_TTL.toSeconds())
            );

            if (!Long.valueOf(1).equals(updated)) {
                throw unavailable();
            }

        } catch (GatewayPolicyException exception) {
            throw exception;
        } catch (Exception exception) {
            log.error("Idempotency Redis operation failed", exception);
            throw unavailable();
        }
    }

    private String fingerprint(
            HttpServletRequest request,
            byte[] body
    ) {
        String metadata = "%s\n%s\n%s\n%s\n%s".formatted(
                request.getMethod(),
                request.getRequestURI(),
                request.getQueryString(),
                request.getContentType(), hash(body)
        );

        return hash(metadata);
    }

    private String hash(String value) {
        return hash(value.getBytes(StandardCharsets.UTF_8));
    }

    private String hash(byte[] value) {
        try {
            MessageDigest digest =
                    MessageDigest.getInstance("SHA-256");

            return HexFormat.of()
                    .formatHex(digest.digest(value));

        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private GatewayPolicyException unavailable() {
        return new GatewayPolicyException(
                HttpStatus.SERVICE_UNAVAILABLE,
                "Idempotency service is temporarily unavailable",
                "IDEMPOTENCY_UNAVAILABLE"
        );
    }
}