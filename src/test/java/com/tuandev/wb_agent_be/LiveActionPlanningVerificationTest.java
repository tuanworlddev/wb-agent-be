package com.tuandev.wb_agent_be;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tuandev.wb_agent_be.domain.entity.ActionOutcomeEvaluationResult;
import com.tuandev.wb_agent_be.domain.entity.ActionOutcomeReevaluationStatus;
import com.tuandev.wb_agent_be.domain.entity.ActionPlanIntent;
import com.tuandev.wb_agent_be.domain.entity.ActionPlanRiskLevel;
import com.tuandev.wb_agent_be.domain.entity.ActionPlanSourceType;
import com.tuandev.wb_agent_be.domain.entity.ActionPlanStatus;
import com.tuandev.wb_agent_be.domain.entity.ActionTargetType;
import com.tuandev.wb_agent_be.domain.entity.ActionType;
import com.tuandev.wb_agent_be.domain.entity.AiAnalysisIntent;
import com.tuandev.wb_agent_be.domain.entity.AiAnalysisStatus;
import com.tuandev.wb_agent_be.domain.entity.AiRiskLevel;
import com.tuandev.wb_agent_be.domain.entity.AnalyticsAggregationLevel;
import com.tuandev.wb_agent_be.domain.entity.CompetitorPricePosition;
import com.tuandev.wb_agent_be.domain.entity.CompetitorStrength;
import com.tuandev.wb_agent_be.domain.entity.ControlPlaneConfigKey;
import com.tuandev.wb_agent_be.domain.entity.ControlPlaneScope;
import com.tuandev.wb_agent_be.domain.entity.ControlPlaneValueType;
import com.tuandev.wb_agent_be.domain.entity.RecommendationPriority;
import com.tuandev.wb_agent_be.domain.entity.RecommendationStatus;
import com.tuandev.wb_agent_be.domain.entity.ResearchIngestionStatus;
import com.tuandev.wb_agent_be.domain.entity.ResearchSourceType;
import com.tuandev.wb_agent_be.domain.entity.SeasonalOpportunityType;
import com.tuandev.wb_agent_be.domain.entity.SeasonalTrendDirection;
import com.tuandev.wb_agent_be.domain.entity.ShopStatus;
import com.tuandev.wb_agent_be.domain.entity.UserRole;
import com.tuandev.wb_agent_be.domain.entity.UserStatus;
import com.tuandev.wb_agent_be.domain.entity.WbActionOutcomeEntity;
import com.tuandev.wb_agent_be.domain.entity.WbActionPlanEntity;
import com.tuandev.wb_agent_be.domain.entity.WbAiAnalysisRequestEntity;
import com.tuandev.wb_agent_be.domain.entity.WbAiRecommendationEntity;
import com.tuandev.wb_agent_be.domain.entity.WbAnalyticsProductHistoryEntity;
import com.tuandev.wb_agent_be.domain.entity.WbAnalyticsProductSnapshotEntity;
import com.tuandev.wb_agent_be.domain.entity.WbCardEntity;
import com.tuandev.wb_agent_be.domain.entity.WbCompetitorInsightEntity;
import com.tuandev.wb_agent_be.domain.entity.WbControlPlaneConfigEntity;
import com.tuandev.wb_agent_be.domain.entity.WbRecommendationEntity;
import com.tuandev.wb_agent_be.domain.entity.WbResearchChunkEntity;
import com.tuandev.wb_agent_be.domain.entity.WbResearchDocumentEntity;
import com.tuandev.wb_agent_be.domain.entity.WbResearchSourceEntity;
import com.tuandev.wb_agent_be.domain.entity.WbSeasonalOpportunityEntity;
import com.tuandev.wb_agent_be.domain.entity.WbShopEntity;
import com.tuandev.wb_agent_be.domain.entity.WbUserEntity;
import com.tuandev.wb_agent_be.domain.repository.WbActionOutcomeRepository;
import com.tuandev.wb_agent_be.domain.repository.WbActionPlanRepository;
import com.tuandev.wb_agent_be.domain.repository.WbAiAnalysisRequestRepository;
import com.tuandev.wb_agent_be.domain.repository.WbAiRecommendationRepository;
import com.tuandev.wb_agent_be.domain.repository.WbAnalyticsProductHistoryRepository;
import com.tuandev.wb_agent_be.domain.repository.WbAnalyticsProductSnapshotRepository;
import com.tuandev.wb_agent_be.domain.repository.WbCardRepository;
import com.tuandev.wb_agent_be.domain.repository.WbCompetitorInsightRepository;
import com.tuandev.wb_agent_be.domain.repository.WbControlPlaneConfigRepository;
import com.tuandev.wb_agent_be.domain.repository.WbRecommendationRepository;
import com.tuandev.wb_agent_be.domain.repository.WbResearchChunkRepository;
import com.tuandev.wb_agent_be.domain.repository.WbResearchDocumentRepository;
import com.tuandev.wb_agent_be.domain.repository.WbResearchSourceRepository;
import com.tuandev.wb_agent_be.domain.repository.WbSeasonalOpportunityRepository;
import com.tuandev.wb_agent_be.domain.repository.WbShopRepository;
import com.tuandev.wb_agent_be.domain.repository.WbStrategyRepository;
import com.tuandev.wb_agent_be.domain.repository.WbUserRepository;
import com.tuandev.wb_agent_be.security.JwtUtils;
import com.tuandev.wb_agent_be.service.RecommendationService;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import javax.sql.DataSource;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.hamcrest.Matchers.greaterThan;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:postgresql://localhost:5432/wb_agent?currentSchema=live_action_planning_verification",
        "spring.datasource.username=wb_user",
        "spring.datasource.password=wb_password",
        "spring.datasource.driver-class-name=org.postgresql.Driver",
        "spring.jpa.hibernate.ddl-auto=none",
        "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.PostgreSQLDialect",
        "spring.jpa.properties.hibernate.default_schema=live_action_planning_verification",
        "spring.flyway.enabled=true",
        "spring.flyway.default-schema=live_action_planning_verification",
        "spring.flyway.schemas=live_action_planning_verification",
        "spring.flyway.create-schemas=true",
        "sync.scheduler.initial-delay=24h",
        "monitoring.scheduler.initial-delay=24h",
        "monitoring.scheduler.fixed-delay=24h"
})
class LiveActionPlanningVerificationTest {

    private static final Logger log = LoggerFactory.getLogger(LiveActionPlanningVerificationTest.class);
    private static final String LIVE_SCHEMA = "live_action_planning_verification";

    @Autowired private DataSource dataSource;
    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private JwtUtils jwtUtils;
    @Autowired private WbUserRepository userRepository;
    @Autowired private WbShopRepository shopRepository;
    @Autowired private WbCardRepository cardRepository;
    @Autowired private WbAnalyticsProductSnapshotRepository snapshotRepository;
    @Autowired private WbAnalyticsProductHistoryRepository historyRepository;
    @Autowired private WbCompetitorInsightRepository competitorInsightRepository;
    @Autowired private WbSeasonalOpportunityRepository seasonalOpportunityRepository;
    @Autowired private WbControlPlaneConfigRepository controlPlaneConfigRepository;
    @Autowired private WbResearchSourceRepository researchSourceRepository;
    @Autowired private WbResearchDocumentRepository researchDocumentRepository;
    @Autowired private WbResearchChunkRepository researchChunkRepository;
    @Autowired private WbAiAnalysisRequestRepository analysisRequestRepository;
    @Autowired private WbAiRecommendationRepository aiRecommendationRepository;
    @Autowired private WbRecommendationRepository recommendationRepository;
    @Autowired private WbActionPlanRepository actionPlanRepository;
    @Autowired private WbActionOutcomeRepository actionOutcomeRepository;
    @Autowired private WbStrategyRepository strategyRepository;
    @Autowired private RecommendationService recommendationService;

    @Test
    void verifyPlanningMetadataAppearsInStrategiesAndGeneratedActionPlans() throws Exception {
        Flyway flyway = Flyway.configure()
                .dataSource(dataSource)
                .defaultSchema(LIVE_SCHEMA)
                .schemas(LIVE_SCHEMA)
                .createSchemas(true)
                .cleanDisabled(false)
                .load();
        flyway.clean();
        flyway.migrate();

        WbUserEntity user = userRepository.save(WbUserEntity.builder()
                .email("live-planning-" + UUID.randomUUID() + "@test.com")
                .passwordHash("hash")
                .role(UserRole.ROLE_SELLER)
                .status(UserStatus.ACTIVE)
                .build());
        String jwt = jwtUtils.generateJwtToken(user.getEmail(), user.getUserId(), user.getRole().name());

        WbShopEntity shop = shopRepository.save(WbShopEntity.builder()
                .user(user)
                .name("Live Planning Shop")
                .status(ShopStatus.ACTIVE)
                .build());

        WbCardEntity card = new WbCardEntity();
        card.setShop(shop);
        card.setNmId(523700001L);
        card.setImtId(777001L);
        card.setTitle("Planning Verification Coat");
        card.setDescription("Planning verification card description.");
        card.setIsActive(true);
        card.setCreatedAt(OffsetDateTime.parse("2026-03-31T00:00:00Z"));
        card.setUpdatedAt(OffsetDateTime.parse("2026-03-31T00:00:00Z"));
        card.setSyncedAt(OffsetDateTime.parse("2026-03-31T00:00:00Z"));
        card = cardRepository.save(card);

        WbAnalyticsProductSnapshotEntity snapshot = new WbAnalyticsProductSnapshotEntity();
        snapshot.setShop(shop);
        snapshot.setCard(card);
        snapshot.setNmId(card.getNmId());
        snapshot.setTitle(card.getTitle());
        snapshot.setSelectedStartDate(LocalDate.parse("2026-03-01"));
        snapshot.setSelectedEndDate(LocalDate.parse("2026-03-30"));
        snapshot.setSelectedOpenCount(140L);
        snapshot.setSelectedCartCount(18L);
        snapshot.setSelectedOrderCount(5L);
        snapshot.setSelectedBuyoutCount(4L);
        snapshot.setSelectedAddToCartPercent(13);
        snapshot.setSelectedCartToOrderPercent(27);
        snapshot.setSelectedBuyoutPercent(80);
        snapshot.setCurrency("RUB");
        snapshot.setSyncedAt(OffsetDateTime.parse("2026-03-31T00:00:00Z"));
        snapshotRepository.save(snapshot);

        historyRepository.save(history(shop, card, LocalDate.parse("2026-03-20"), 35L, 2L));
        historyRepository.save(history(shop, card, LocalDate.parse("2026-03-30"), 65L, 5L));

        WbCompetitorInsightEntity competitorInsight = new WbCompetitorInsightEntity();
        competitorInsight.setShop(shop);
        competitorInsight.setCard(card);
        competitorInsight.setNmId(card.getNmId());
        competitorInsight.setProductTitle(card.getTitle());
        competitorInsight.setScore(74);
        competitorInsight.setPricePosition(CompetitorPricePosition.CHEAPER);
        competitorInsight.setContentStrength(CompetitorStrength.STRONGER);
        competitorInsight.setImageStrength(CompetitorStrength.STRONGER);
        competitorInsight.setReviewStrength(CompetitorStrength.STRONGER);
        competitorInsight.setGapSummary("Competitors show stronger listing proof.");
        competitorInsight.setSuggestedImprovements("Tighten description and proof blocks.");
        competitorInsight.setSupportingSignals(Map.of("source", "live-test"));
        competitorInsight.setCreatedAt(OffsetDateTime.parse("2026-03-31T00:00:00Z"));
        competitorInsight.setUpdatedAt(OffsetDateTime.parse("2026-03-31T00:00:00Z"));
        competitorInsightRepository.save(competitorInsight);

        WbSeasonalOpportunityEntity seasonalOpportunity = new WbSeasonalOpportunityEntity();
        seasonalOpportunity.setShop(shop);
        seasonalOpportunity.setCard(card);
        seasonalOpportunity.setNmId(card.getNmId());
        seasonalOpportunity.setProductTitle(card.getTitle());
        seasonalOpportunity.setCardActive(true);
        seasonalOpportunity.setSeasonalType(SeasonalOpportunityType.IN_SEASON_PUSH);
        seasonalOpportunity.setTrendDirection(SeasonalTrendDirection.RISING);
        seasonalOpportunity.setScore(67);
        seasonalOpportunity.setReasonSummary("Demand is rising.");
        seasonalOpportunity.setSuggestedAction("Improve the listing before pushing more reach.");
        seasonalOpportunity.setSelectedStartDate(LocalDate.parse("2026-03-01"));
        seasonalOpportunity.setSelectedEndDate(LocalDate.parse("2026-03-30"));
        seasonalOpportunity.setSupportingSignals(Map.of("source", "live-test"));
        seasonalOpportunity.setCreatedAt(OffsetDateTime.parse("2026-03-31T00:00:00Z"));
        seasonalOpportunity.setUpdatedAt(OffsetDateTime.parse("2026-03-31T00:00:00Z"));
        seasonalOpportunityRepository.save(seasonalOpportunity);

        seedResearchPolicy();
        seedResearchChunk(
                ResearchSourceType.INTERNAL_DOCUMENT,
                "ACTION_PLANNING.md",
                "Action planning guidance",
                "listing optimization improve listing before promotion competitor gaps rising demand action planning sequencing"
        );

        seedSuccessfulOutcome(shop, ActionType.RUN_AI_ANALYSIS, ActionPlanIntent.AI_ANALYSIS, ActionPlanRiskLevel.MEDIUM, 1);
        seedSuccessfulOutcome(shop, ActionType.RUN_AI_ANALYSIS, ActionPlanIntent.AI_ANALYSIS, ActionPlanRiskLevel.MEDIUM, 2);
        seedSuccessfulOutcome(shop, ActionType.RUN_AI_ANALYSIS, ActionPlanIntent.AI_ANALYSIS, ActionPlanRiskLevel.MEDIUM, 3);

        WbAiAnalysisRequestEntity analysisRequest = new WbAiAnalysisRequestEntity();
        analysisRequest.setShop(shop);
        analysisRequest.setIntent(AiAnalysisIntent.SLOW_MOVERS);
        analysisRequest.setStatus(AiAnalysisStatus.COMPLETED);
        analysisRequest.setContextJson(Map.of("focusNmIds", List.of(card.getNmId())));
        analysisRequest.setRequestedAt(OffsetDateTime.parse("2026-03-31T00:10:00Z"));
        analysisRequest.setCompletedAt(OffsetDateTime.parse("2026-03-31T00:10:05Z"));
        analysisRequest = analysisRequestRepository.save(analysisRequest);

        WbAiRecommendationEntity aiRecommendation = new WbAiRecommendationEntity();
        aiRecommendation.setAnalysisRequest(analysisRequest);
        aiRecommendation.setShop(shop);
        aiRecommendation.setModelName("live-local");
        aiRecommendation.setSummary("Listing quality needs work before more traffic.");
        aiRecommendation.setKeyFindings(List.of("Competitors are proving more content value."));
        aiRecommendation.setReasons(List.of("Competitor pressure is rising while demand is improving."));
        aiRecommendation.setSuggestedActions(List.of("Improve the listing before promotion."));
        aiRecommendation.setRiskLevel(AiRiskLevel.MEDIUM);
        aiRecommendation.setGeneratedAt(OffsetDateTime.parse("2026-03-31T00:10:05Z"));
        aiRecommendation = aiRecommendationRepository.save(aiRecommendation);
        recommendationService.createRecommendations(shop, analysisRequest, aiRecommendation);

        String strategyJson = mockMvc.perform(post("/api/shops/{shopId}/strategies/generate", shop.getShopId())
                        .header("Authorization", "Bearer " + jwt)
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].supporting_signals.planningInfluenceSummary").exists())
                .andExpect(jsonPath("$.items[0].supporting_signals.plannedActionOrder").isArray())
                .andExpect(jsonPath("$.items[0].action_plans[0].planning_details.preparationPriorityScore", greaterThan(0)))
                .andExpect(jsonPath("$.items[0].action_plans[0].planning_details.sequencingOrder", greaterThanOrEqualTo(1)))
                .andReturn()
                .getResponse()
                .getContentAsString();

        JsonNode strategies = objectMapper.readTree(strategyJson).path("items");
        JsonNode optimizationStrategy = null;
        for (JsonNode item : strategies) {
            if ("OPTIMIZATION".equals(item.path("strategy_type").asText())) {
                optimizationStrategy = item;
                break;
            }
        }

        assertTrue(optimizationStrategy != null, "Expected optimization strategy to be generated");
        assertTrue(optimizationStrategy.path("supporting_signals").path("plannedActionOrder").get(0).asText().contains("PREPARE_LISTING_UPDATE"));
        assertTrue(optimizationStrategy.path("action_plans").get(0).path("planning_details").path("planningInfluenceSummary").asText().length() > 10);

        Long firstActionPlanId = optimizationStrategy.path("action_plans").get(0).path("id").asLong();
        mockMvc.perform(get("/api/shops/{shopId}/action-plans/{actionPlanId}", shop.getShopId(), firstActionPlanId)
                        .header("Authorization", "Bearer " + jwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.planning_details.preparationPriorityScore", greaterThan(0)))
                .andExpect(jsonPath("$.planning_details.sequencingOrder", greaterThanOrEqualTo(1)));

        log.info(
                "LIVE_ACTION_PLANNING_EVIDENCE shopId={} strategies={} actionPlans={} plannedOrder={} firstActionType={} firstActionPriority={}",
                shop.getShopId(),
                strategyRepository.countByShop_ShopId(shop.getShopId()),
                actionPlanRepository.countByShop_ShopId(shop.getShopId()),
                optimizationStrategy.path("supporting_signals").path("plannedActionOrder").toString(),
                optimizationStrategy.path("action_plans").get(0).path("action_type").asText(),
                optimizationStrategy.path("action_plans").get(0).path("planning_details").path("preparationPriorityScore").asInt()
        );
    }

    private void seedResearchPolicy() {
        controlPlaneConfigRepository.save(controlPlaneConfig(
                ControlPlaneConfigKey.FEATURE_RESEARCH_INGESTION,
                ControlPlaneValueType.BOOLEAN,
                true
        ));
        controlPlaneConfigRepository.save(controlPlaneConfig(
                ControlPlaneConfigKey.ALLOWED_RESEARCH_SOURCES,
                ControlPlaneValueType.STRING_LIST,
                List.of(ResearchSourceType.INTERNAL_DOCUMENT.name())
        ));
    }

    private WbControlPlaneConfigEntity controlPlaneConfig(ControlPlaneConfigKey key,
                                                          ControlPlaneValueType valueType,
                                                          Object value) {
        WbControlPlaneConfigEntity config = new WbControlPlaneConfigEntity();
        config.setConfigGroup(key.group());
        config.setConfigKey(key);
        config.setScope(ControlPlaneScope.GLOBAL);
        config.setValueType(valueType);
        config.setEnabled(true);
        config.setUpdatedAt(OffsetDateTime.parse("2026-03-31T00:00:00Z"));
        config.setUpdatedByUserId(1L);
        switch (valueType) {
            case BOOLEAN -> config.setBooleanValue((Boolean) value);
            case STRING_LIST -> config.setJsonValue("[\"" + ((List<?>) value).getFirst() + "\"]");
            default -> throw new IllegalArgumentException("Unsupported test config value type: " + valueType);
        }
        return config;
    }

    private void seedResearchChunk(ResearchSourceType sourceType,
                                   String reference,
                                   String title,
                                   String content) {
        WbResearchSourceEntity source = new WbResearchSourceEntity();
        source.setSourceType(sourceType);
        source.setSourceReference(reference);
        source.setTitle(title);
        source.setEnabled(true);
        source.setIngestionStatus(ResearchIngestionStatus.INDEXED);
        source.setNormalizedMetadata(Map.of("title", title));
        source.setFetchedAt(OffsetDateTime.parse("2026-03-31T00:00:00Z"));
        source.setIndexedAt(OffsetDateTime.parse("2026-03-31T00:00:01Z"));
        source.setLastContentChecksum(Integer.toHexString(content.hashCode()));
        source.setContentVersion(1L);
        source.setCreatedByUserId(1L);
        source.setUpdatedByUserId(1L);
        source.setCreatedAt(OffsetDateTime.parse("2026-03-31T00:00:00Z"));
        source.setUpdatedAt(OffsetDateTime.parse("2026-03-31T00:00:01Z"));
        source = researchSourceRepository.save(source);

        WbResearchDocumentEntity document = new WbResearchDocumentEntity();
        document.setSource(source);
        document.setContentChecksum(Integer.toHexString(content.hashCode()));
        document.setContentVersion(1L);
        document.setParsedText(content);
        document.setNormalizedMetadata(Map.of("title", title, "sourceType", sourceType.name()));
        document.setIndexedAt(OffsetDateTime.parse("2026-03-31T00:00:01Z"));
        document.setCreatedAt(OffsetDateTime.parse("2026-03-31T00:00:01Z"));
        document.setUpdatedAt(OffsetDateTime.parse("2026-03-31T00:00:01Z"));
        document = researchDocumentRepository.save(document);

        WbResearchChunkEntity chunk = new WbResearchChunkEntity();
        chunk.setSource(source);
        chunk.setDocument(document);
        chunk.setChunkIndex(0);
        chunk.setContentChecksum(Integer.toHexString(content.hashCode()));
        chunk.setChunkText(content);
        chunk.setNormalizedMetadata(Map.of("title", title));
        chunk.setCreatedAt(OffsetDateTime.parse("2026-03-31T00:00:01Z"));
        chunk.setUpdatedAt(OffsetDateTime.parse("2026-03-31T00:00:01Z"));
        researchChunkRepository.save(chunk);
    }

    private WbAnalyticsProductHistoryEntity history(WbShopEntity shop,
                                                    WbCardEntity card,
                                                    LocalDate bucketDate,
                                                    long openCount,
                                                    long orderCount) {
        WbAnalyticsProductHistoryEntity history = new WbAnalyticsProductHistoryEntity();
        history.setShop(shop);
        history.setCard(card);
        history.setNmId(card.getNmId());
        history.setAggregationLevel(AnalyticsAggregationLevel.DAY);
        history.setBucketDate(bucketDate);
        history.setOpenCount(openCount);
        history.setCartCount(Math.max(1, openCount / 6));
        history.setOrderCount(orderCount);
        history.setBuyoutCount(Math.max(1, orderCount - 1));
        history.setOrderSum(orderCount * 4000L);
        history.setSyncedAt(OffsetDateTime.parse("2026-03-31T00:00:00Z"));
        return history;
    }

    private void seedSuccessfulOutcome(WbShopEntity shop,
                                       ActionType actionType,
                                       ActionPlanIntent intent,
                                       ActionPlanRiskLevel riskLevel,
                                       int sequence) {
        OffsetDateTime createdAt = OffsetDateTime.parse("2026-03-31T00:00:00Z").plusMinutes(sequence);

        WbActionPlanEntity actionPlan = new WbActionPlanEntity();
        actionPlan.setShop(shop);
        actionPlan.setSourceType(ActionPlanSourceType.SYSTEM);
        actionPlan.setIntent(intent);
        actionPlan.setActionType(actionType);
        actionPlan.setTargetType(ActionTargetType.SHOP);
        actionPlan.setTargetId(shop.getShopId());
        actionPlan.setTitle(actionType.name());
        actionPlan.setReasonSummary("Seeded successful outcome");
        actionPlan.setProposedPayload(Map.of("sequence", sequence));
        actionPlan.setRiskLevel(riskLevel);
        actionPlan.setStatus(ActionPlanStatus.EXECUTED);
        actionPlan.setCreatedAt(createdAt);
        actionPlan.setUpdatedAt(createdAt.plusMinutes(1));
        actionPlan.setApprovedAt(createdAt.plusSeconds(30));
        actionPlan.setExecutedAt(createdAt.plusMinutes(1));
        actionPlan = actionPlanRepository.save(actionPlan);

        WbActionOutcomeEntity outcome = new WbActionOutcomeEntity();
        outcome.setActionPlan(actionPlan);
        outcome.setShop(shop);
        outcome.setActionType(actionType);
        outcome.setBeforeMetrics(Map.of(
                "analytics", Map.of("orderCount", sequence, "openCount", 20 + sequence),
                "recommendations", Map.of("openCount", 4)
        ));
        outcome.setAfterMetrics(Map.of(
                "analytics", Map.of("orderCount", sequence + 1, "openCount", 24 + sequence),
                "recommendations", Map.of("openCount", 3)
        ));
        outcome.setDeltaMetrics(Map.of(
                "avgDeltaOrderCount", 1,
                "deltaOpenCount", -1,
                "riskImproved", true
        ));
        outcome.setEvaluationResult(ActionOutcomeEvaluationResult.SUCCESS);
        outcome.setEvaluationReason("Seeded success");
        outcome.setMeasuredFrom(createdAt.minusDays(1));
        outcome.setMeasuredTo(createdAt);
        outcome.setEvaluatedAt(createdAt.plusMinutes(1));
        outcome.setCreatedAt(createdAt.plusMinutes(1));
        outcome.setReevaluationStatus(ActionOutcomeReevaluationStatus.NONE);
        actionOutcomeRepository.save(outcome);
    }
}
