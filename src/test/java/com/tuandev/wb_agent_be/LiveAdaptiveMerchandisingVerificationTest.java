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
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:postgresql://localhost:5432/wb_agent?currentSchema=live_adaptive_merchandising_verification",
        "spring.datasource.username=wb_user",
        "spring.datasource.password=wb_password",
        "spring.datasource.driver-class-name=org.postgresql.Driver",
        "spring.jpa.hibernate.ddl-auto=none",
        "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.PostgreSQLDialect",
        "spring.jpa.properties.hibernate.default_schema=live_adaptive_merchandising_verification",
        "spring.flyway.enabled=true",
        "spring.flyway.default-schema=live_adaptive_merchandising_verification",
        "spring.flyway.schemas=live_adaptive_merchandising_verification",
        "spring.flyway.create-schemas=true",
        "sync.scheduler.initial-delay=24h",
        "monitoring.scheduler.initial-delay=24h",
        "monitoring.scheduler.fixed-delay=24h"
})
class LiveAdaptiveMerchandisingVerificationTest {

    private static final Logger log = LoggerFactory.getLogger(LiveAdaptiveMerchandisingVerificationTest.class);
    private static final String LIVE_SCHEMA = "live_adaptive_merchandising_verification";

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
    @Autowired private RecommendationService recommendationService;

    @Test
    void verifyMerchandisingDecisionMetadataAppearsInStrategiesAndRecommendations() throws Exception {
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
                .email("live-merch-" + UUID.randomUUID() + "@test.com")
                .passwordHash("hash")
                .role(UserRole.ROLE_SELLER)
                .status(UserStatus.ACTIVE)
                .build());
        String jwt = jwtUtils.generateJwtToken(user.getEmail(), user.getUserId(), user.getRole().name());

        WbShopEntity shop = shopRepository.save(WbShopEntity.builder()
                .user(user)
                .name("Live Merchandising Shop")
                .status(ShopStatus.ACTIVE)
                .build());

        WbCardEntity card = new WbCardEntity();
        card.setShop(shop);
        card.setNmId(523600001L);
        card.setImtId(888001L);
        card.setTitle("Adaptive Merchandising Coat");
        card.setDescription("Adaptive merchandising verification card description.");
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
        snapshot.setSelectedOpenCount(120L);
        snapshot.setSelectedCartCount(20L);
        snapshot.setSelectedOrderCount(6L);
        snapshot.setSelectedBuyoutCount(5L);
        snapshot.setSelectedAddToCartPercent(16);
        snapshot.setSelectedCartToOrderPercent(30);
        snapshot.setSelectedBuyoutPercent(83);
        snapshot.setCurrency("RUB");
        snapshot.setSyncedAt(OffsetDateTime.parse("2026-03-31T00:00:00Z"));
        snapshotRepository.save(snapshot);

        historyRepository.save(history(shop, card, LocalDate.parse("2026-03-20"), 25L, 2L));
        historyRepository.save(history(shop, card, LocalDate.parse("2026-03-30"), 60L, 5L));

        WbCompetitorInsightEntity competitorInsight = new WbCompetitorInsightEntity();
        competitorInsight.setShop(shop);
        competitorInsight.setCard(card);
        competitorInsight.setNmId(card.getNmId());
        competitorInsight.setProductTitle(card.getTitle());
        competitorInsight.setScore(72);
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
        seasonalOpportunity.setScore(68);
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
                "MERCHANDISING_DECISIONS.md",
                "Merchandising Guidance",
                "listing optimization improve listing before promotion competitor gaps rising demand merchandising sequencing"
        );

        seedSuccessfulOutcome(shop, ActionType.RUN_AI_ANALYSIS, ActionPlanIntent.AI_ANALYSIS, ActionPlanRiskLevel.MEDIUM, 1);
        seedSuccessfulOutcome(shop, ActionType.RUN_AI_ANALYSIS, ActionPlanIntent.AI_ANALYSIS, ActionPlanRiskLevel.MEDIUM, 2);
        seedSuccessfulOutcome(shop, ActionType.RUN_AI_ANALYSIS, ActionPlanIntent.AI_ANALYSIS, ActionPlanRiskLevel.MEDIUM, 3);

        WbAiAnalysisRequestEntity analysisRequest = new WbAiAnalysisRequestEntity();
        analysisRequest.setShop(shop);
        analysisRequest.setIntent(AiAnalysisIntent.SLOW_MOVERS);
        analysisRequest.setStatus(AiAnalysisStatus.COMPLETED);
        analysisRequest.setRequestedAt(OffsetDateTime.parse("2026-03-31T00:10:00Z"));
        analysisRequest.setCompletedAt(OffsetDateTime.parse("2026-03-31T00:10:05Z"));
        analysisRequest.setWindowDays(30);
        analysisRequest.setItemLimit(5);
        analysisRequest.setContextJson(Map.of("focusNmIds", List.of(card.getNmId())));
        analysisRequest = analysisRequestRepository.save(analysisRequest);

        WbAiRecommendationEntity aiRecommendation = new WbAiRecommendationEntity();
        aiRecommendation.setAnalysisRequest(analysisRequest);
        aiRecommendation.setShop(shop);
        aiRecommendation.setModelName("live-local");
        aiRecommendation.setSummary("Listing proof is weaker than current demand and competitor pressure justify.");
        aiRecommendation.setKeyFindings(List.of("Competitors show stronger proof while demand is rising."));
        aiRecommendation.setReasons(List.of("Description and merchandising quality need improvement first."));
        aiRecommendation.setSuggestedActions(List.of("Prepare a focused listing improvement."));
        aiRecommendation.setRiskLevel(AiRiskLevel.MEDIUM);
        aiRecommendation.setGeneratedAt(OffsetDateTime.parse("2026-03-31T00:10:05Z"));
        aiRecommendation = aiRecommendationRepository.save(aiRecommendation);

        WbRecommendationEntity savedRecommendation =
                recommendationService.createRecommendations(shop, analysisRequest, aiRecommendation).getFirst();

        String strategyJson = mockMvc.perform(post("/api/shops/{shopId}/strategies/generate", shop.getShopId())
                        .header("Authorization", "Bearer " + jwt)
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].supporting_signals.merchandisingOpportunitySummary").exists())
                .andExpect(jsonPath("$.items[0].supporting_signals.merchandisingRecommendedNextActionType").exists())
                .andExpect(jsonPath("$.items[0].supporting_signals.merchandisingSignalCount", greaterThan(0)))
                .andReturn()
                .getResponse()
                .getContentAsString();

        String recommendationJson = mockMvc.perform(get("/api/shops/{shopId}/recommendations", shop.getShopId())
                        .header("Authorization", "Bearer " + jwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].merchandising_details.merchandisingRiskLevel").exists())
                .andExpect(jsonPath("$.items[0].merchandising_details.merchandisingRecommendedNextActionType").exists())
                .andExpect(jsonPath("$.items[0].merchandising_details.merchandisingSignalCount", greaterThan(0)))
                .andReturn()
                .getResponse()
                .getContentAsString();

        JsonNode strategy = objectMapper.readTree(strategyJson).path("items").get(0);
        JsonNode recommendation = objectMapper.readTree(recommendationJson).path("items").get(0);

        assertEquals(savedRecommendation.getId().intValue(), recommendation.path("id").asInt());
        assertTrue(savedRecommendation.getMerchandisingDetails().containsKey("merchandisingOpportunitySummary"));
        assertTrue(strategy.path("supporting_signals").path("merchandisingInfluenceSummary").isTextual());
        assertTrue(recommendation.path("merchandising_details").path("merchandisingInfluenceSummary").isTextual());

        log.info(
                "LIVE_ADAPTIVE_MERCHANDISING_EVIDENCE shopId={} strategyMerchSignals={} recommendationMerchSignals={} nextAction={} strategyNextAction={}",
                shop.getShopId(),
                recommendation.path("merchandising_details").path("merchandisingSignalCount").asInt(),
                strategy.path("supporting_signals").path("merchandisingSignalCount").asInt(),
                recommendation.path("merchandising_details").path("merchandisingRecommendedNextActionType").asText(),
                strategy.path("supporting_signals").path("merchandisingRecommendedNextActionType").asText()
        );
    }

    private WbAnalyticsProductHistoryEntity history(WbShopEntity shop, WbCardEntity card, LocalDate date, long openCount, long orderCount) {
        WbAnalyticsProductHistoryEntity history = new WbAnalyticsProductHistoryEntity();
        history.setShop(shop);
        history.setCard(card);
        history.setNmId(card.getNmId());
        history.setTitle(card.getTitle());
        history.setAggregationLevel(AnalyticsAggregationLevel.DAY);
        history.setBucketDate(date);
        history.setCurrency("RUB");
        history.setOpenCount(openCount);
        history.setOrderCount(orderCount);
        history.setSyncedAt(OffsetDateTime.parse("2026-03-31T00:00:00Z"));
        return history;
    }

    private void seedResearchPolicy() {
        saveControlPlaneBoolean(ControlPlaneConfigKey.FEATURE_RESEARCH_INGESTION, true);
        saveControlPlaneStringList(ControlPlaneConfigKey.ALLOWED_RESEARCH_SOURCES, "[\"INTERNAL_DOCUMENT\"]");
    }

    private void saveControlPlaneBoolean(ControlPlaneConfigKey key, boolean value) {
        WbControlPlaneConfigEntity entity = new WbControlPlaneConfigEntity();
        entity.setConfigGroup(key.group());
        entity.setConfigKey(key);
        entity.setValueType(ControlPlaneValueType.BOOLEAN);
        entity.setScope(ControlPlaneScope.GLOBAL);
        entity.setEnabled(true);
        entity.setBooleanValue(value);
        entity.setUpdatedByUserId(1L);
        entity.setUpdatedAt(OffsetDateTime.parse("2026-03-31T00:00:00Z"));
        controlPlaneConfigRepository.save(entity);
    }

    private void saveControlPlaneStringList(ControlPlaneConfigKey key, String jsonValue) {
        WbControlPlaneConfigEntity entity = new WbControlPlaneConfigEntity();
        entity.setConfigGroup(key.group());
        entity.setConfigKey(key);
        entity.setValueType(ControlPlaneValueType.STRING_LIST);
        entity.setScope(ControlPlaneScope.GLOBAL);
        entity.setEnabled(true);
        entity.setJsonValue(jsonValue);
        entity.setUpdatedByUserId(1L);
        entity.setUpdatedAt(OffsetDateTime.parse("2026-03-31T00:00:00Z"));
        controlPlaneConfigRepository.save(entity);
    }

    private void seedResearchChunk(ResearchSourceType sourceType, String sourceReference, String title, String chunkText) {
        OffsetDateTime now = OffsetDateTime.parse("2026-03-31T00:00:00Z");
        WbResearchSourceEntity source = new WbResearchSourceEntity();
        source.setSourceType(sourceType);
        source.setSourceReference(sourceReference);
        source.setTitle(title);
        source.setEnabled(true);
        source.setIngestionStatus(ResearchIngestionStatus.INDEXED);
        source.setLastContentChecksum(title + "-checksum");
        source.setContentVersion(1L);
        source.setFetchedAt(now);
        source.setIndexedAt(now);
        source.setNormalizedMetadata(Map.of("title", title));
        source.setCreatedByUserId(1L);
        source.setUpdatedByUserId(1L);
        source.setCreatedAt(now);
        source.setUpdatedAt(now);
        source = researchSourceRepository.save(source);

        WbResearchDocumentEntity document = new WbResearchDocumentEntity();
        document.setSource(source);
        document.setContentChecksum(title + "-checksum");
        document.setContentVersion(1L);
        document.setParsedText(chunkText);
        document.setNormalizedMetadata(Map.of("title", title));
        document.setIndexedAt(now);
        document.setCreatedAt(now);
        document.setUpdatedAt(now);
        document = researchDocumentRepository.save(document);

        WbResearchChunkEntity chunk = new WbResearchChunkEntity();
        chunk.setSource(source);
        chunk.setDocument(document);
        chunk.setChunkIndex(0);
        chunk.setContentChecksum(title + "-checksum");
        chunk.setChunkText(chunkText);
        chunk.setNormalizedMetadata(Map.of("title", title));
        chunk.setCreatedAt(now);
        chunk.setUpdatedAt(now);
        researchChunkRepository.save(chunk);
    }

    private void seedSuccessfulOutcome(WbShopEntity shop,
                                       ActionType actionType,
                                       ActionPlanIntent intent,
                                       ActionPlanRiskLevel riskLevel,
                                       int index) {
        OffsetDateTime timestamp = OffsetDateTime.parse("2026-03-31T00:00:00Z").plusMinutes(index);
        WbActionPlanEntity actionPlan = new WbActionPlanEntity();
        actionPlan.setShop(shop);
        actionPlan.setSourceType(ActionPlanSourceType.SYSTEM);
        actionPlan.setIntent(intent);
        actionPlan.setActionType(actionType);
        actionPlan.setTargetType(ActionTargetType.SHOP);
        actionPlan.setTargetId(shop.getShopId());
        actionPlan.setTitle(actionType.name());
        actionPlan.setReasonSummary("Live merchandising learning seed");
        actionPlan.setProposedPayload(Map.of("index", index));
        actionPlan.setRiskLevel(riskLevel);
        actionPlan.setStatus(ActionPlanStatus.EXECUTED);
        actionPlan.setCreatedAt(timestamp.minusMinutes(1));
        actionPlan.setApprovedAt(timestamp.minusSeconds(30));
        actionPlan.setExecutedAt(timestamp);
        actionPlan.setUpdatedAt(timestamp);
        actionPlan = actionPlanRepository.save(actionPlan);

        WbActionOutcomeEntity outcome = new WbActionOutcomeEntity();
        outcome.setActionPlan(actionPlan);
        outcome.setShop(shop);
        outcome.setActionType(actionType);
        outcome.setBeforeMetrics(Map.of("analysis", Map.of("completedAnalysisCount", index)));
        outcome.setAfterMetrics(Map.of("analysis", Map.of("completedAnalysisCount", index + 1)));
        outcome.setDeltaMetrics(Map.of("avgDeltaOrderCount", 1.0, "riskImprovedRate", 1.0));
        outcome.setEvaluationResult(ActionOutcomeEvaluationResult.SUCCESS);
        outcome.setEvaluationReason("Live merchandising learning seed success.");
        outcome.setMeasuredFrom(timestamp.minusMinutes(5));
        outcome.setMeasuredTo(timestamp);
        outcome.setEvaluatedAt(timestamp);
        outcome.setReevaluationStatus(ActionOutcomeReevaluationStatus.COMPLETED);
        outcome.setReevaluationAttemptedAt(timestamp.plusHours(2));
        outcome.setReevaluationResult(ActionOutcomeEvaluationResult.SUCCESS);
        outcome.setReevaluationReason("Delayed evaluation confirmed the success.");
        outcome.setReevaluationMetrics(Map.of("analysis", Map.of("completedAnalysisCount", index + 2)));
        outcome.setReevaluationDeltaMetrics(Map.of("avgDeltaOrderCount", 2.0, "riskImprovedRate", 1.0));
        outcome.setCreatedAt(timestamp);
        actionOutcomeRepository.save(outcome);
    }
}
