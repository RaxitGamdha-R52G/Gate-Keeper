package tech.raxit.gatekeeper.analytics.repository;

import org.bson.Document;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.annotation.Id;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.aggregation.Aggregation;
import org.springframework.data.mongodb.core.aggregation.AggregationOperation;
import org.springframework.data.mongodb.core.aggregation.AggregationOptions;
import org.springframework.data.mongodb.core.aggregation.AggregationResults;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.stereotype.Repository;

import tech.raxit.gatekeeper.analytics.document.GatewayAnalyticsDocument;
import tech.raxit.gatekeeper.analytics.dto.request.AnalyticsFilter;
import tech.raxit.gatekeeper.analytics.model.DistributionMetric;
import tech.raxit.gatekeeper.analytics.model.LatencyMetric;
import tech.raxit.gatekeeper.analytics.model.ProcessingMetric;
import tech.raxit.gatekeeper.contracts.analytics.GatewayOutcome;

import java.time.Duration;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import static tech.raxit.gatekeeper.analytics.model.ProcessingMetric.*;

@Repository
public class AnalyticsQueryRepository {

    private final MongoTemplate mongoTemplate;
    private final Duration maxExecutionTime;

    private static final List<Double> LATENCY_PERCENTILES =
            List.of(
                    0.50,
                    0.75,
                    0.90,
                    0.95,
                    0.99,
                    0.999
            );

    private static final List<LatencyMetric> GATEWAY_CHILD_METRICS =
            List.of(
                    LatencyMetric.ROUTE_MATCHING,
                    LatencyMetric.METHOD_VALIDATION,
                    LatencyMetric.RATE_LIMIT,
                    LatencyMetric.REQUEST_BODY_READ,
                    LatencyMetric.TARGET_RESOLUTION,
                    LatencyMetric.REQUEST_HEADER_TRANSFORMATION,
                    LatencyMetric.IDEMPOTENCY_LOOKUP,
                    LatencyMetric.UPSTREAM,
                    LatencyMetric.IDEMPOTENCY_COMPLETION,
                    LatencyMetric.RESPONSE_HEADER_TRANSFORMATION
            );

    public AnalyticsQueryRepository(
            MongoTemplate mongoTemplate,
            @Value("${gatekeeper.analytics.query.max-execution-time:10s}") Duration maxExecutionTime
    ) {
        if (maxExecutionTime.isNegative() || maxExecutionTime.isZero()) {
            throw new IllegalArgumentException(
                    "Maximum query execution time must be positive"
            );
        }

        this.mongoTemplate = mongoTemplate;
        this.maxExecutionTime = maxExecutionTime;
    }

    public TrafficCounts getTrafficCounts(AnalyticsFilter filter) {
        Aggregation aggregation = Aggregation.newAggregation(
                Aggregation.match(buildCriteria(filter)),
                buildTrafficGroupStage()
        ).withOptions(
                AggregationOptions.builder()
                        .maxTime(maxExecutionTime)
                        .build()
        );

        AggregationResults<TrafficCounts> results =
                mongoTemplate.aggregate(
                        aggregation,
                        mongoTemplate.getCollectionName(
                                GatewayAnalyticsDocument.class
                        ),
                        TrafficCounts.class
                );

        TrafficCounts result = results.getUniqueMappedResult();

        if (result == null) {
            return new TrafficCounts(
                    0L,
                    0L,
                    0L,
                    0L,
                    0L,
                    0L
            );
        }

        return result;
    }

    private Criteria buildCriteria(AnalyticsFilter filter) {
        Criteria criteria = Criteria.where("timestamp")
                .gte(filter.from())
                .lt(filter.to());

        if (filter.organizationId() != null) {
            criteria.and("organizationId")
                    .is(filter.organizationId());
        }

        if (filter.routeDatabaseId() != null) {
            criteria.and("routeDatabaseId")
                    .is(filter.routeDatabaseId());
        }

        if (filter.gatewayInstanceId() != null) {
            criteria.and("gatewayInstanceId")
                    .is(filter.gatewayInstanceId());
        }

        if (filter.httpMethod() != null) {
            criteria.and("httpMethod")
                    .is(filter.httpMethod());
        }

        return criteria;
    }

    private AggregationOperation buildTrafficGroupStage() {
        return context -> new Document(
                "$group",
                new Document("_id", null)
                        .append(
                                "totalRequests",
                                new Document("$sum", 1L)
                        )
                        .append(
                                "informationalResponses",
                                countStatusRange(100, 200)
                        )
                        .append(
                                "successfulResponses",
                                countStatusRange(200, 300)
                        )
                        .append(
                                "redirectResponses",
                                countStatusRange(300, 400)
                        )
                        .append(
                                "clientErrors",
                                countStatusRange(400, 500)
                        )
                        .append(
                                "serverErrors",
                                countStatusRange(500, 600)
                        )
        );
    }

    private Document countStatusRange(
            int inclusiveStart,
            int exclusiveEnd
    ) {
        Document condition = new Document(
                "$and",
                List.of(
                        new Document(
                                "$gte",
                                List.of(
                                        "$statusCode",
                                        inclusiveStart
                                )
                        ),
                        new Document(
                                "$lt",
                                List.of(
                                        "$statusCode",
                                        exclusiveEnd
                                )
                        )
                )
        );

        return new Document(
                "$sum",
                new Document(
                        "$cond",
                        List.of(
                                condition,
                                1L,
                                0L
                        )
                )
        );
    }

    public record TrafficCounts(
            long totalRequests,
            long informationalResponses,
            long successfulResponses,
            long redirectResponses,
            long clientErrors,
            long serverErrors
    ) {
    }

    public LatencyStatistics getLatencyStatistics(
            AnalyticsFilter filter,
            LatencyMetric metric
    ) {
        String fieldPath = metric.getFieldPath();

        Aggregation aggregation = Aggregation.newAggregation(
                Aggregation.match(
                        buildCriteria(filter)
                ),
                Aggregation.match(
                        Criteria.where(fieldPath)
                                .gte(0L)
                ),
                buildLatencyGroupStage(metric)
        ).withOptions(
                AggregationOptions.builder()
                        .maxTime(maxExecutionTime)
                        .build()
        );

        AggregationResults<LatencyStatistics> results =
                mongoTemplate.aggregate(
                        aggregation,
                        mongoTemplate.getCollectionName(
                                GatewayAnalyticsDocument.class
                        ),
                        LatencyStatistics.class
                );

        LatencyStatistics statistics =
                results.getUniqueMappedResult();

        if (statistics == null) {
            return new LatencyStatistics(
                    0L,
                    null,
                    null,
                    null,
                    null,
                    List.of()
            );
        }

        return statistics;
    }

    private AggregationOperation buildLatencyGroupStage(LatencyMetric metric) {
        String fieldReference = "$" + metric.getFieldPath();

        return context -> new Document(
                "$group",
                new Document("_id", null)
                    .append(
                            "sampleCount",
                            new Document("$sum", 1L)
                    )
                    .append(
                            "minimumNanos",
                            new Document(
                                    "$min",
                                    fieldReference
                            )
                    )
                    .append(
                            "maximumNanos",
                            new Document(
                                    "$max",
                                    fieldReference
                            )
                    )
                    .append(
                            "averageNanos",
                            new Document(
                                    "$avg",
                                    fieldReference
                            )
                    )
                    .append(
                            "standardDeviationNanos",
                            new Document(
                                    "$stdDevPop",
                                    fieldReference
                            )
                    )
                    .append(
                            "percentilesNanos",
                            new Document(
                                    "$percentile",
                                    new Document(
                                            "input",
                                            fieldReference
                                    )
                                    .append(
                                            "p",
                                            LATENCY_PERCENTILES
                                    )
                                    .append(
                                            "method",
                                            "approximate"
                                    )
                            )
                    )
        );
    }

    public record LatencyStatistics(
            long sampleCount,
            Long minimumNanos,
            Long maximumNanos,
            Double averageNanos,
            Double standardDeviationNanos,
            List<Double> percentilesNanos
    ) {
    }

    public List<DistributionCount> getDistributionCounts(
            AnalyticsFilter filter,
            DistributionMetric metric
    ) {
        String fieldPath = metric.getFieldPath();

        Aggregation aggregation = Aggregation.newAggregation(
                Aggregation.match(
                        buildCriteria(filter)
                ),
                Aggregation.match(
                        Criteria.where(fieldPath)
                                .ne(null)
                ),
                buildDistributionGroupStage(metric),
                Aggregation.sort(
                        Sort.by(
                                Sort.Order.desc("count"),
                                Sort.Order.asc("_id")
                        )
                )
        ).withOptions(
                AggregationOptions.builder()
                        .maxTime(maxExecutionTime)
                        .build()
        );

        AggregationResults<DistributionCount> results =
                mongoTemplate.aggregate(
                        aggregation,
                        mongoTemplate.getCollectionName(
                                GatewayAnalyticsDocument.class
                        ),
                        DistributionCount.class
                );

        return results.getMappedResults();
    }

    private AggregationOperation buildDistributionGroupStage(DistributionMetric metric) {
        String fieldReference = "$" + metric.getFieldPath();

        return context -> new Document(
                "$group",
                new Document(
                        "_id",
                        fieldReference
                )
                    .append(
                            "count",
                            new Document("$sum", 1L)
                    )
        );
    }

    public record DistributionCount(
            @Id Object value,
            long count
    ) {
    }

    private Document countWhen(Object condition) {
        return new Document(
                "$sum",
                new Document(
                        "$cond",
                        List.of(
                                condition,
                                1L,
                                0L
                        )
                )
        );
    }

    private Document equalsValue(
            String fieldPath,
            Object value
    ) {
        return new Document(
                "$eq",
                List.of(
                        "$" + fieldPath,
                        value
                )
        );
    }

    private Document and(Object... conditions) {
        return new Document(
                "$and",
                List.of(conditions)
        );
    }

    private Document not(Object condition) {
        return new Document(
                "$not",
                List.of(condition)
        );
    }

    private Document isMeasured(String fieldPath) {
        return new Document(
                "$isNumber",
                "$" + fieldPath
        );
    }

    private Document outcomeIs(GatewayOutcome outcome) {
        return equalsValue(
                "outcome",
                outcome.name()
        );
    }

    private <T> T aggregateSingle(
            AnalyticsFilter filter,
            AggregationOperation groupStage,
            Class<T> resultType,
            T emptyResult
    ) {
        Aggregation aggregation = Aggregation.newAggregation(
                Aggregation.match(
                        buildCriteria(filter)
                ),
                groupStage
        ).withOptions(
                AggregationOptions.builder()
                        .maxTime(maxExecutionTime)
                        .build()
        );

        T result = mongoTemplate.aggregate(
                aggregation,
                mongoTemplate.getCollectionName(
                        GatewayAnalyticsDocument.class
                ),
                resultType
        ).getUniqueMappedResult();

        return result == null
                ? emptyResult
                : result;
    }

    private Document rateLimitEnforced() {
        return and(
                isMeasured(
                        "rateLimitLimit"
                ),
                new Document(
                        "$gt",
                        List.of(
                                "$rateLimitLimit",
                                0L
                        )
                )
        );
    }

    private Document validQuotaObservation() {
        return and(
                rateLimitEnforced(),
                isMeasured(
                        "rateLimitRemaining"
                ),
                new Document(
                        "$gte",
                        List.of(
                                "$rateLimitRemaining",
                                0L
                        )
                ),
                new Document(
                        "$lte",
                        List.of(
                                "$rateLimitRemaining",
                                "$rateLimitLimit"
                        )
                )
        );
    }

    private Document quotaUtilizationPercentage() {
        Document consumedQuota = new Document(
                "$subtract",
                List.of(
                        "$rateLimitLimit",
                        "$rateLimitRemaining"
                )
        );

        Document utilizationRatio = new Document(
                "$divide",
                List.of(
                        consumedQuota,
                        "$rateLimitLimit"
                )
        );

        Document utilizationPercentage = new Document(
                "$multiply",
                List.of(
                        utilizationRatio,
                        100.0
                )
        );

        return new Document(
                "$cond",
                new Document(
                        "if",
                        validQuotaObservation()
                )
                        .append(
                                "then",
                                utilizationPercentage
                        )
                        .append(
                                "else",
                                null
                        )
        );
    }

    private AggregationOperation buildRateLimitGroupStage() {
        Document evaluationAttempted = isMeasured(
                "timings.rateLimitDurationNanos"
        );

        Document enforced = rateLimitEnforced();

        Document rejected = equalsValue(
                "rateLimited",
                true
        );

        Document allowed = and(
                enforced,
                equalsValue(
                        "rateLimited",
                        false
                )
        );

        Document infrastructureFailure = outcomeIs(
                GatewayOutcome.RATE_LIMIT_UNAVAILABLE
        );

        Document utilization = quotaUtilizationPercentage();

        return context -> new Document(
                "$group",
                new Document("_id", null)
                        .append(
                                "totalRequests",
                                new Document("$sum", 1L)
                        )
                        .append(
                                "evaluationAttempts",
                                countWhen(evaluationAttempted)
                        )
                        .append(
                                "enforcedEvaluations",
                                countWhen(enforced)
                        )
                        .append(
                                "allowedRequests",
                                countWhen(allowed)
                        )
                        .append(
                                "rejectedRequests",
                                countWhen(rejected)
                        )
                        .append(
                                "infrastructureFailures",
                                countWhen(infrastructureFailure)
                        )
                        .append(
                                "utilizationSampleCount",
                                countWhen(
                                        validQuotaObservation()
                                )
                        )
                        .append(
                                "minimumObservedUtilizationPercentage",
                                new Document(
                                        "$min",
                                        utilization
                                )
                        )
                        .append(
                                "maximumObservedUtilizationPercentage",
                                new Document(
                                        "$max",
                                        utilization
                                )
                        )
                        .append(
                                "averageObservedUtilizationPercentage",
                                new Document(
                                        "$avg",
                                        utilization
                                )
                        )
        );
    }

    public RateLimitCounts getRateLimitCounts(AnalyticsFilter filter) {
        return aggregateSingle(
                filter,
                buildRateLimitGroupStage(),
                RateLimitCounts.class,
                RateLimitCounts.empty()
        );
    }

    public record RateLimitCounts(
            long totalRequests,
            long evaluationAttempts,
            long enforcedEvaluations,
            long allowedRequests,
            long rejectedRequests,
            long infrastructureFailures,
            long utilizationSampleCount,
            Double minimumObservedUtilizationPercentage,
            Double maximumObservedUtilizationPercentage,
            Double averageObservedUtilizationPercentage
    ) {
        public static RateLimitCounts empty() {
            return new RateLimitCounts(
                    0L,
                    0L,
                    0L,
                    0L,
                    0L,
                    0L,
                    0L,
                    null,
                    null,
                    null
            );
        }
    }

    private AggregationOperation buildIdempotencyGroupStage() {
        Document enabled = equalsValue(
                "idempotencyEnabled",
                true
        );

        Document disabled = equalsValue(
                "idempotencyEnabled",
                false
        );

        Document lookupAttempted = isMeasured(
                "timings.idempotencyLookupDurationNanos"
        );

        Document completionAttempted = isMeasured(
                "timings.idempotencyCompletionDurationNanos"
        );

        Document enabledLookupAttempted = and(
                enabled,
                lookupAttempted
        );

        Document replayed = equalsValue(
                "idempotencyReplay",
                true
        );

        Document infrastructureFailure = outcomeIs(
                GatewayOutcome.IDEMPOTENCY_UNAVAILABLE
        );

        Document lookupInfrastructureFailure = and(
                infrastructureFailure,
                lookupAttempted,
                not(completionAttempted)
        );

        Document completionInfrastructureFailure = and(
                infrastructureFailure,
                completionAttempted
        );

        Document upstreamAvoided = and(
                replayed,
                equalsValue(
                        "forwardingAttempted",
                        false
                )
        );

        return context -> new Document(
                "$group",
                new Document("_id", null)
                        .append(
                                "totalRequests",
                                new Document("$sum", 1L)
                        )
                        .append(
                                "enabledRouteRequests",
                                countWhen(enabled)
                        )
                        .append(
                                "disabledRouteRequests",
                                countWhen(disabled)
                        )
                        .append(
                                "lookupAttempts",
                                countWhen(lookupAttempted)
                        )
                        .append(
                                "enabledLookupAttempts",
                                countWhen(enabledLookupAttempted)
                        )
                        .append(
                                "disabledLookupAttempts",
                                countWhen(
                                        and(
                                                disabled,
                                                lookupAttempted
                                        )
                                )
                        )
                        .append(
                                "replayedRequests",
                                countWhen(replayed)
                        )
                        .append(
                                "conflictingRequests",
                                countWhen(
                                        and(
                                                enabledLookupAttempted,
                                                outcomeIs(
                                                        GatewayOutcome.IDEMPOTENCY_CONFLICT
                                                )
                                        )
                                )
                        )
                        .append(
                                "inProgressRejections",
                                countWhen(
                                        and(
                                                enabledLookupAttempted,
                                                outcomeIs(
                                                        GatewayOutcome.IDEMPOTENCY_IN_PROGRESS
                                                )
                                        )
                                )
                        )
                        .append(
                                "invalidKeyRejections",
                                countWhen(
                                        and(
                                                enabledLookupAttempted,
                                                outcomeIs(
                                                        GatewayOutcome.IDEMPOTENCY_KEY_INVALID
                                                )
                                        )
                                )
                        )
                        .append(
                                "authenticationRequiredRejections",
                                countWhen(
                                        and(
                                                enabledLookupAttempted,
                                                outcomeIs(
                                                        GatewayOutcome.AUTHENTICATION_REQUIRED
                                                )
                                        )
                                )
                        )
                        .append(
                                "lookupInfrastructureFailures",
                                countWhen(lookupInfrastructureFailure)
                        )
                        .append(
                                "completionInfrastructureFailures",
                                countWhen(completionInfrastructureFailure)
                        )
                        .append(
                                "completionAttempts",
                                countWhen(completionAttempted)
                        )
                        .append(
                                "upstreamCallsAvoided",
                                countWhen(upstreamAvoided)
                        )
        );
    }

    public IdempotencyCounts getIdempotencyCounts(AnalyticsFilter filter) {
        return aggregateSingle(
                filter,
                buildIdempotencyGroupStage(),
                IdempotencyCounts.class,
                IdempotencyCounts.empty()
        );
    }

    public record IdempotencyCounts(
            long totalRequests,
            long enabledRouteRequests,
            long disabledRouteRequests,
            long lookupAttempts,
            long enabledLookupAttempts,
            long disabledLookupAttempts,
            long replayedRequests,
            long conflictingRequests,
            long inProgressRejections,
            long invalidKeyRejections,
            long authenticationRequiredRejections,
            long lookupInfrastructureFailures,
            long completionInfrastructureFailures,
            long completionAttempts,
            long upstreamCallsAvoided
    ) {
        public static IdempotencyCounts empty() {
            return new IdempotencyCounts(
                    0L, 0L, 0L, 0L, 0L,
                    0L, 0L, 0L, 0L, 0L,
                    0L, 0L, 0L, 0L, 0L
            );
        }
    }

    private Document normalizedTiming(String fieldPath) {
        String reference = "$" + fieldPath;

        Document valid = and(
                isMeasured(fieldPath),
                new Document(
                        "$gte",
                        List.of(reference, 0L)
                )
        );

        return new Document(
                "$cond",
                new Document("if", valid)
                        .append("then", reference)
                        .append("else", null)
        );
    }

    private Document durationDifference(
            Object parentDuration,
            Object childDuration
    ) {
        Document valid = and(
                new Document(
                        "$isNumber",
                        parentDuration
                ),
                new Document(
                        "$isNumber",
                        childDuration
                ),
                new Document(
                        "$gte",
                        List.of(
                                parentDuration,
                                childDuration
                        )
                )
        );

        return new Document(
                "$cond",
                new Document("if", valid)
                        .append(
                                "then",
                                new Document(
                                        "$subtract",
                                        List.of(
                                                parentDuration,
                                                childDuration
                                        )
                                )
                        )
                        .append("else", null)
        );
    }

    private Document upstreamDurationForSubtraction() {
        return new Document(
                "$cond",
                new Document(
                        "if",
                        equalsValue(
                                "forwardingAttempted",
                                false
                        )
                )
                        .append("then", 0L)
                        .append(
                                "else",
                                normalizedTiming(
                                        "timings.upstreamDurationNanos"
                                )
                        )
        );
    }

    private Document measuredGatewayChildrenDuration() {
        List<Object> expressions = new ArrayList<>();

        for (LatencyMetric metric : GATEWAY_CHILD_METRICS) {
            Object expression;

            if (metric == LatencyMetric.UPSTREAM) {
                expression = upstreamDurationForSubtraction();

            } else {
                expression = new Document(
                        "$ifNull",
                        List.of(
                                normalizedTiming(
                                        metric.getFieldPath()
                                ),
                                0L
                        )
                );
            }
            expressions.add(expression);
        }

        return new Document(
                "$add",
                expressions
        );
    }

    private Object processingMetricExpression(ProcessingMetric metric) {
        if (!metric.isDerived()) {
            return normalizedTiming(
                    metric.getLatencyMetric()
                            .getFieldPath()
            );
        }

        Object total = normalizedTiming(
                LatencyMetric.TOTAL.getFieldPath()
        );

        Object gateway = normalizedTiming(
                LatencyMetric.GATEWAY.getFieldPath()
        );

        Object upstream = upstreamDurationForSubtraction();

        return switch (metric) {
            case EXCLUSIVE_GATEWAY ->
                    durationDifference(
                            gateway,
                            upstream
                    );

            case NON_UPSTREAM ->
                    durationDifference(
                            total,
                            upstream
                    );

            case OUTSIDE_GATEWAY ->
                    durationDifference(
                            total,
                            new Document(
                                    "$ifNull",
                                    List.of(
                                            gateway,
                                            0L
                                    )
                            )
                    );

            case UNACCOUNTED_GATEWAY ->

                    durationDifference(
                            gateway,
                            measuredGatewayChildrenDuration()
                    );

            default -> throw new IllegalArgumentException(
                    "Unsupported derived metric: " + metric
            );
        };
    }

    private AggregationOperation buildProcessingProjectionStage() {
        return context -> {
            Document projection = new Document("_id", 0);

            for (ProcessingMetric metric : ProcessingMetric.values()) {
                projection.append(
                        metric.name(),
                        processingMetricExpression(metric)
                );
            }

            return new Document(
                    "$project",
                    projection
            );
        };
    }

    private void appendProcessingAccumulators(
            Document group,
            ProcessingMetric metric
    ) {
        String prefix = metric.name();

        String reference = "$" + prefix;

        group.append(
                prefix + "_count",
                countWhen(
                        new Document("$isNumber", reference)
                )
        );

        group.append(
                prefix + "_sum",
                new Document("$sum", reference)
        );

        group.append(
                prefix + "_min",
                new Document("$min", reference)
        );

        group.append(
                prefix + "_max",
                new Document("$max", reference)
        );

        group.append(
                prefix + "_avg",
                new Document("$avg", reference)
        );

        group.append(
                prefix + "_stdDev",
                new Document("$stdDevPop", reference)
        );

        group.append(
                prefix + "_percentiles",
                new Document(
                        "$percentile",
                        new Document("input", reference)
                                .append(
                                        "p",
                                        LATENCY_PERCENTILES
                                )
                                .append(
                                        "method",
                                        "approximate"
                                )
                )
        );
    }

    private AggregationOperation buildProcessingGroupStage() {
        return context -> {
            Document group = new Document("_id", null)
                    .append(
                            "totalRequests",
                            new Document("$sum", 1L)
                    );

            for (ProcessingMetric metric : ProcessingMetric.values()) {
                appendProcessingAccumulators(
                        group,
                        metric
                );
            }

            return new Document("$group", group);
        };
    }

    public record ProcessingStatistics(
            long sampleCount,
            double totalDurationNanos,
            Double minimumNanos,
            Double maximumNanos,
            Double averageNanos,
            Double standardDeviationNanos,
            List<Double> percentilesNanos
    ) {
        public static ProcessingStatistics empty() {
            return new ProcessingStatistics(
                    0L,
                    0.0,
                    null,
                    null,
                    null,
                    null,
                    List.of()
            );
        }
    }

    public record ProcessingCounts(
            long totalRequests,
            Map<ProcessingMetric, ProcessingStatistics> statistics
    ) {
    }

    private long readLong(
            Document document,
            String field
    ) {
        Object value = document.get(field);

        return value instanceof Number number
                ? number.longValue()
                : 0L;
    }

    private Double readDouble(
            Document document,
            String field
    ) {
        Object value = document.get(field);

        return value instanceof Number number
                ? number.doubleValue()
                : null;
    }

    private List<Double> readPercentiles(
            Document document,
            String field
    ) {
        Object value = document.get(field);

        if (!(value instanceof List<?> values)) {
            return List.of();
        }

        return values.stream()
                .map(item -> item instanceof Number number
                        ? number.doubleValue()
                        : null
                )
                .toList();
    }

    private ProcessingStatistics mapProcessingStatistics(
            Document document,
            ProcessingMetric metric
    ) {
        String prefix = metric.name();

        long sampleCount = readLong(
                document,
                prefix + "_count"
        );

        if (sampleCount == 0) {
            return ProcessingStatistics.empty();
        }

        Double totalDuration = readDouble(
                document,
                prefix + "_sum"
        );

        return new ProcessingStatistics(
                sampleCount,
                totalDuration == null
                        ? 0.0
                        : totalDuration,
                readDouble(document, prefix + "_min"),
                readDouble(document, prefix + "_max"),
                readDouble(document, prefix + "_avg"),
                readDouble(document, prefix + "_stdDev"),
                readPercentiles(
                        document,
                        prefix + "_percentiles"
                )
        );
    }

    public ProcessingCounts getProcessingCounts(AnalyticsFilter filter) {
        Aggregation aggregation = Aggregation.newAggregation(
                Aggregation.match(
                        buildCriteria(filter)
                ),
                buildProcessingProjectionStage(),
                buildProcessingGroupStage()
        ).withOptions(
                AggregationOptions.builder()
                        .maxTime(maxExecutionTime)
                        .build()
        );

        Document result = mongoTemplate.aggregate(
                aggregation,
                mongoTemplate.getCollectionName(
                        GatewayAnalyticsDocument.class
                ),
                Document.class
        ).getUniqueMappedResult();

        Map<ProcessingMetric, ProcessingStatistics> statistics =
                new EnumMap<>(ProcessingMetric.class);

        for (ProcessingMetric metric : ProcessingMetric.values()) {

            ProcessingStatistics metricStatistics =
                    result == null
                            ? ProcessingStatistics.empty()
                            : mapProcessingStatistics(
                                    result,
                                    metric
                            );

            statistics.put(
                    metric,
                    metricStatistics
            );
        }

        long totalRequests = result == null
                ? 0L
                : readLong(result, "totalRequests");

        return new ProcessingCounts(
                totalRequests,
                statistics
        );
    }
}