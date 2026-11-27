package tech.raxit.gatekeeper.analytics.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import tech.raxit.gatekeeper.analytics.document.GatewayAnalyticsDocument;
import tech.raxit.gatekeeper.analytics.mapper.GatewayAnalyticsMapper;
import tech.raxit.gatekeeper.analytics.repository.GatewayAnalyticsRepository;
import tech.raxit.gatekeeper.contracts.analytics.GatewayAnalyticsEvent;

@Slf4j
@Service
@RequiredArgsConstructor
public class AnalyticsIngestionService {

    private final GatewayAnalyticsRepository repository;
    private final GatewayAnalyticsMapper mapper;

    public boolean ingest(GatewayAnalyticsEvent event) {
        GatewayAnalyticsDocument document = mapper.toDocument(event);

        try {
            repository.insert(document);

            return true;

        } catch (DuplicateKeyException exception) {
            log.debug("Analytics event already exists: eventId={}", event.eventId());

            return false;
        }
    }
}