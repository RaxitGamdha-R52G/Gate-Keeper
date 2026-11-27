package tech.raxit.gatekeeper.analytics.config;

import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.Index;
import org.springframework.data.mongodb.core.index.IndexOperations;

import tech.raxit.gatekeeper.analytics.document.GatewayAnalyticsDocument;

import java.time.Duration;

@Configuration(proxyBeanMethods = false)
public class AnalyticsMongoConfig {

    @Bean
    public ApplicationRunner analyticsIndexes(MongoTemplate mongoTemplate) {
        return _ -> {
            IndexOperations indexes = mongoTemplate.indexOps(
                    GatewayAnalyticsDocument.class
            );

            // Organization analytics
            indexes.createIndex(
                    new Index()
                            .on("organizationId", Sort.Direction.ASC)
                            .on("timestamp", Sort.Direction.DESC)
                            .named("idx_organization_timestamp")
            );

            // Route analytics
            indexes.createIndex(
                    new Index()
                            .on("organizationId", Sort.Direction.ASC)
                            .on("routeDatabaseId", Sort.Direction.ASC)
                            .on("timestamp", Sort.Direction.DESC)
                            .named("idx_organization_route_timestamp")
            );

            // Status analytics
            indexes.createIndex(
                    new Index()
                            .on("organizationId", Sort.Direction.ASC)
                            .on("statusCode", Sort.Direction.ASC)
                            .on("timestamp", Sort.Direction.DESC)
                            .named("idx_organization_status_timestamp")
            );

            // Correlation ID lookup
            indexes.createIndex(
                    new Index()
                            .on("correlationId", Sort.Direction.ASC)
                            .named("idx_correlation_id")
            );

            // Platform-wide analytics
            indexes.createIndex(
                    new Index()
                            .on("timestamp", Sort.Direction.DESC)
                            .named("idx_timestamp")
            );

            // Automatic expiration
            indexes.createIndex(
                    new Index()
                            .on("expiresAt", Sort.Direction.ASC)
                            .expire(Duration.ZERO)
                            .named("ttl_expires_at")
            );
        };
    }
}