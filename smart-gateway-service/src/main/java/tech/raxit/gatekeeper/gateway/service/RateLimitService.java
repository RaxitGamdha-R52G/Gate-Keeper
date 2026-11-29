package tech.raxit.gatekeeper.gateway.service;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import tech.raxit.gatekeeper.gateway.dto.GatewayRoute;
import tech.raxit.gatekeeper.gateway.exception.GatewayPolicyException;
import tech.raxit.gatekeeper.gateway.model.RateLimitResult;
import tech.raxit.gatekeeper.security.identity.CurrentIdentity;

import java.util.Collections;

@lombok.extern.slf4j.Slf4j
@Service
public class RateLimitService {
    private static final long WINDOW_SECONDS = 60;

    private final StringRedisTemplate redisTemplate;
    private final DefaultRedisScript<String> rateLimitScript;
    private final CurrentIdentity currentIdentity;

    public RateLimitService(
            StringRedisTemplate redisTemplate,
            CurrentIdentity currentIdentity
    ) {
        this.redisTemplate = redisTemplate;
        this.currentIdentity = currentIdentity;

        rateLimitScript = new DefaultRedisScript<>();
        rateLimitScript.setResultType(String.class);

        rateLimitScript.setScriptText(
                """
                        local current = redis.call('INCR', KEYS[1])
                        
                        if current == 1 or redis.call('TTL', KEYS[1]) < 0 then
                            redis.call('EXPIRE', KEYS[1], ARGV[1])
                        end
                        
                        local ttl = redis.call('TTL', KEYS[1])
                        
                        return tostring(current) .. ':' .. tostring(ttl)
                        """
        );
    }

    public RateLimitResult check(GatewayRoute route) {
        if (route.getRequestsPerMinute() == null) {
            return RateLimitResult.skipped();
        }

        String key = "gateway:rate:user:%d:%s:%s".formatted(
                route.getOrganizationId(),
                route.getRouteId(),
                currentIdentity.getUsername()
        );

        try {
            String result = redisTemplate.execute(
                    rateLimitScript,
                    Collections.singletonList(key),
                    String.valueOf(WINDOW_SECONDS)
            );

            if (result == null || !result.contains(":")) {
                throw unavailable();
            }

            String[] values = result.split(":");

            long current = Long.parseLong(values[0]);
            long ttl = Math.max(Long.parseLong(values[1]), 1);

            long limit = route.getRequestsPerMinute();

            return new RateLimitResult(
                    current <= limit,
                    limit,
                    Math.max(limit - current, 0),
                    ttl
            );
        } catch (GatewayPolicyException exception) {
            throw exception;
        } catch (Exception e) {
            log.error("Rate limit Redis operation failed", e);
            throw unavailable();
        }
    }

    private GatewayPolicyException unavailable() {
        return new GatewayPolicyException(
                HttpStatus.SERVICE_UNAVAILABLE,
                "Rate limiting is temporarily unavailable",
                "POLICY_UNAVAILABLE"
        );
    }
}
