package tech.raxit.gatekeeper.analytics.repository;

import org.springframework.data.mongodb.repository.MongoRepository;

import tech.raxit.gatekeeper.analytics.document.GatewayAnalyticsDocument;

public interface GatewayAnalyticsRepository
        extends MongoRepository<GatewayAnalyticsDocument, String> {

}