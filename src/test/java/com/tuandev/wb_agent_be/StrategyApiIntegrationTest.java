package com.tuandev.wb_agent_be;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tuandev.wb_agent_be.domain.entity.ActionPlanRiskLevel;
import com.tuandev.wb_agent_be.domain.entity.AdsCandidateType;
import com.tuandev.wb_agent_be.domain.entity.AdsReadinessLevel;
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
import com.tuandev.wb_agent_be.domain.entity.StrategyStatus;
import com.tuandev.wb_agent_be.domain.entity.StrategyTimeHorizon;
import com.tuandev.wb_agent_be.domain.entity.StrategyType;
import com.tuandev.wb_agent_be.domain.entity.UserRole;
import com.tuandev.wb_agent_be.domain.entity.UserStatus;
import com.tuandev.wb_agent_be.domain.entity.WbAdsIntelligenceEntity;
import com.tuandev.wb_agent_be.domain.entity.WbAiAnalysisRequestEntity;
import com.tuandev.wb_agent_be.domain.entity.WbAiRecommendationEntity;
import com.tuandev.wb_agent_be.domain.entity.WbAnalyticsProductSnapshotEntity;
import com.tuandev.wb_agent_be.domain.entity.WbCardEntity;
import com.tuandev.wb_agent_be.domain.entity.WbControlPlaneConfigEntity;
import com.tuandev.wb_agent_be.domain.entity.WbRecommendationEntity;
import com.tuandev.wb_agent_be.domain.entity.WbResearchChunkEntity;
import com.tuandev.wb_agent_be.domain.entity.WbResearchDocumentEntity;
import com.tuandev.wb_agent_be.domain.entity.WbResearchSourceEntity;
import com.tuandev.wb_agent_be.domain.entity.WbSeasonalOpportunityEntity;
import com.tuandev.wb_agent_be.domain.entity.WbShopEntity;
import com.tuandev.wb_agent_be.domain.entity.WbStrategyEntity;
import com.tuandev.wb_agent_be.domain.entity.WbUserEntity;
import com.tuandev.wb_agent_be.domain.repository.WbActionPlanRepository;
import com.tuandev.wb_agent_be.domain.repository.WbAdsIntelligenceRepository;
import com.tuandev.wb_agent_be.domain.repository.WbAiAnalysisRequestRepository;
import com.tuandev.wb_agent_be.domain.repository.WbAiRecommendationRepository;
import com.tuandev.wb_agent_be.domain.repository.WbAnalyticsProductSnapshotRepository;
import com.tuandev.wb_agent_be.domain.repository.WbCardRepository;
import com.tuandev.wb_agent_be.domain.repository.WbControlPlaneConfigRepository;
import com.tuandev.wb_agent_be.domain.repository.WbRecommendationRepository;
import com.tuandev.wb_agent_be.domain.repository.WbResearchChunkRepository;
import com.tuandev.wb_agent_be.domain.repository.WbResearchDocumentRepository;
import com.tuandev.wb_agent_be.domain.repository.WbResearchSourceRepository;
import com.tuandev.wb_agent_be.domain.repository.WbSeasonalOpportunityRepository;
import com.tuandev.wb_agent_be.domain.repository.WbShopRepository;
import com.tuandev.wb_agent_be.domain.repository.WbStrategyActionPlanRepository;
import com.tuandev.wb_agent_be.domain.repository.WbStrategyRepository;
import com.tuandev.wb_agent_be.domain.repository.WbUserRepository;
import com.tuandev.wb_agent_be.security.JwtUtils;
import com.tuandev.wb_agent_be.service.DecisionMarketIntelligenceService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class StrategyApiIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private WbUserRepository userRepository;

    @Autowired
    private WbShopRepository shopRepository;

    @Autowired
    private WbCardRepository cardRepository;

    @Autowired
    private WbAnalyticsProductSnapshotRepository analyticsSnapshotRepository;

    @Autowired
    private WbAiAnalysisRequestRepository analysisRequestRepository;

    @Autowired
    private WbAiRecommendationRepository aiRecommendationRepository;

    @Autowired
    private WbRecommendationRepository recommendationRepository;

    @Autowired
    private WbAdsIntelligenceRepository adsIntelligenceRepository;

    @Autowired
    private WbSeasonalOpportunityRepository seasonalOpportunityRepository;

    @Autowired
    private WbStrategyRepository strategyRepository;

    @Autowired
    private WbStrategyActionPlanRepository strategyActionPlanRepository;

    @Autowired
    private WbActionPlanRepository actionPlanRepository;

    @Autowired
    private WbControlPlaneConfigRepository controlPlaneConfigRepository;

    @Autowired
    private WbResearchSourceRepository researchSourceRepository;

    @Autowired
    private WbResearchDocumentRepository researchDocumentRepository;

    @Autowired
    private WbResearchChunkRepository researchChunkRepository;

    @Autowired
    private JwtUtils jwtUtils;

    @MockitoBean
    private DecisionMarketIntelligenceService decisionMarketIntelligenceService;

    private String jwt;
    private Long shopId;
    private Long strategyId;

    @BeforeEach
    void setUp() throws Exception {
        strategyActionPlanRepository.deleteAll();
        strategyRepository.deleteAll();
        actionPlanRepository.deleteAll();
        researchChunkRepository.deleteAll();
        researchDocumentRepository.deleteAll();
        researchSourceRepository.deleteAll();
        controlPlaneConfigRepository.deleteAll();
        recommendationRepository.deleteAll();
        aiRecommendationRepository.deleteAll();
        analysisRequestRepository.deleteAll();
        seasonalOpportunityRepository.deleteAll();
        adsIntelligenceRepository.deleteAll();
        analyticsSnapshotRepository.deleteAll();
        cardRepository.deleteAll();
        shopRepository.deleteAll();
        userRepository.deleteAll();

        WbUserEntity user = userRepository.save(WbUserEntity.builder()
                .email("strategy-api@test.com")
                .passwordHash("hash")
                .role(UserRole.ROLE_SELLER)
                .status(UserStatus.ACTIVE)
                .build());
        jwt = jwtUtils.generateJwtToken(user.getEmail(), user.getUserId(), user.getRole().name());

        WbShopEntity shop = shopRepository.save(WbShopEntity.builder()
                .user(user)
                .name("Strategy API Shop")
                .status(ShopStatus.ACTIVE)
                .build());
        shopId = shop.getShopId();

        WbCardEntity card = new WbCardEntity();
        card.setShop(shop);
        card.setNmId(991L);
        card.setImtId(5001L);
        card.setTitle("Strategy Jacket");
        card.setDescription("Long enough description for strategy tests");
        card.setPhotos(List.of(Map.of("big", "photo-1")));
        card.setCharacteristics(List.of(Map.of("name", "Color", "value", "Black")));
        card.setCreatedAt(OffsetDateTime.parse("2026-03-30T09:00:00Z"));
        card.setUpdatedAt(OffsetDateTime.parse("2026-03-30T09:00:00Z"));
        card.setSyncedAt(OffsetDateTime.parse("2026-03-30T09:00:00Z"));
        card.setIsActive(true);
        card = cardRepository.save(card);

        WbAnalyticsProductSnapshotEntity snapshot = new WbAnalyticsProductSnapshotEntity();
        snapshot.setShop(shop);
        snapshot.setCard(card);
        snapshot.setNmId(card.getNmId());
        snapshot.setSelectedStartDate(LocalDate.parse("2026-03-01"));
        snapshot.setSelectedEndDate(LocalDate.parse("2026-03-30"));
        snapshot.setPastStartDate(LocalDate.parse("2026-01-30"));
        snapshot.setPastEndDate(LocalDate.parse("2026-02-28"));
        snapshot.setCurrency("RUB");
        snapshot.setSelectedOpenCount(120L);
        snapshot.setSelectedCartCount(12L);
        snapshot.setSelectedOrderCount(4L);
        snapshot.setSelectedBuyoutCount(3L);
        snapshot.setSelectedAddToCartPercent(10);
        snapshot.setSelectedCartToOrderPercent(30);
        snapshot.setSelectedBuyoutPercent(75);
        snapshot.setComparisonOpenCountDynamic(25);
        snapshot.setComparisonOrderCountDynamic(15);
        snapshot.setProductRating(4.7);
        snapshot.setSelectedOrderSum(400000L);
        snapshot.setPastOrderCount(2L);
        snapshot.setPastOrderSum(180000L);
        snapshot.setSyncedAt(OffsetDateTime.parse("2026-03-30T09:00:00Z"));
        analyticsSnapshotRepository.save(snapshot);

        WbAiAnalysisRequestEntity analysisRequest = new WbAiAnalysisRequestEntity();
        analysisRequest.setShop(shop);
        analysisRequest.setIntent(com.tuandev.wb_agent_be.domain.entity.AiAnalysisIntent.INVENTORY_HEALTH);
        analysisRequest.setStatus(com.tuandev.wb_agent_be.domain.entity.AiAnalysisStatus.COMPLETED);
        analysisRequest.setContextJson(Map.of("products", List.of()));
        analysisRequest.setRequestedAt(OffsetDateTime.parse("2026-03-30T09:00:00Z"));
        analysisRequest.setCompletedAt(OffsetDateTime.parse("2026-03-30T09:01:00Z"));
        analysisRequest = analysisRequestRepository.save(analysisRequest);

        WbAiRecommendationEntity aiRecommendation = new WbAiRecommendationEntity();
        aiRecommendation.setAnalysisRequest(analysisRequest);
        aiRecommendation.setShop(shop);
        aiRecommendation.setModelName("gemini-mock");
        aiRecommendation.setSummary("summary");
        aiRecommendation.setKeyFindings(List.of("finding"));
        aiRecommendation.setReasons(List.of("reason"));
        aiRecommendation.setSuggestedActions(List.of("action"));
        aiRecommendation.setRiskLevel(com.tuandev.wb_agent_be.domain.entity.AiRiskLevel.HIGH);
        aiRecommendation.setRawResponse(Map.of("summary", "summary"));
        aiRecommendation.setGeneratedAt(OffsetDateTime.parse("2026-03-30T09:02:00Z"));
        aiRecommendation = aiRecommendationRepository.save(aiRecommendation);

        WbRecommendationEntity recommendation = new WbRecommendationEntity();
        recommendation.setShop(shop);
        recommendation.setAnalysisRequest(analysisRequest);
        recommendation.setAiRecommendation(aiRecommendation);
        recommendation.setIntent(com.tuandev.wb_agent_be.domain.entity.AiAnalysisIntent.INVENTORY_HEALTH);
        recommendation.setPriority(RecommendationPriority.CRITICAL);
        recommendation.setRiskLevel(com.tuandev.wb_agent_be.domain.entity.AiRiskLevel.HIGH);
        recommendation.setStatus(RecommendationStatus.OPEN);
        recommendation.setTitle("Restock now");
        recommendation.setSummary("summary");
        recommendation.setReason("reason");
        recommendation.setSuggestedAction("action");
        recommendation.setDedupeKey("strategy-api");
        recommendation.setCreatedAt(OffsetDateTime.parse("2026-03-30T09:03:00Z"));
        recommendation.setUpdatedAt(OffsetDateTime.parse("2026-03-30T09:03:00Z"));
        recommendationRepository.save(recommendation);

        WbAdsIntelligenceEntity ads = new WbAdsIntelligenceEntity();
        ads.setShop(shop);
        ads.setCard(card);
        ads.setNmId(card.getNmId());
        ads.setProductTitle(card.getTitle());
        ads.setCardActive(true);
        ads.setCandidateType(AdsCandidateType.READY_TO_PROMOTE);
        ads.setReadinessLevel(AdsReadinessLevel.HIGH);
        ads.setScore(88);
        ads.setReasonSummary("Ready");
        ads.setSuggestedAction("Scale");
        ads.setSelectedStartDate(LocalDate.parse("2026-03-01"));
        ads.setSelectedEndDate(LocalDate.parse("2026-03-30"));
        ads.setSupportingSignals(Map.of("totalUnits", 20));
        ads.setCreatedAt(OffsetDateTime.parse("2026-03-30T09:04:00Z"));
        ads.setUpdatedAt(OffsetDateTime.parse("2026-03-30T09:04:00Z"));
        adsIntelligenceRepository.save(ads);

        WbSeasonalOpportunityEntity seasonal = new WbSeasonalOpportunityEntity();
        seasonal.setShop(shop);
        seasonal.setCard(card);
        seasonal.setNmId(card.getNmId());
        seasonal.setProductTitle(card.getTitle());
        seasonal.setCardActive(true);
        seasonal.setSeasonalType(SeasonalOpportunityType.IN_SEASON_PUSH);
        seasonal.setTrendDirection(SeasonalTrendDirection.RISING);
        seasonal.setScore(85);
        seasonal.setReasonSummary("In season");
        seasonal.setSuggestedAction("Push");
        seasonal.setSelectedStartDate(LocalDate.parse("2026-03-01"));
        seasonal.setSelectedEndDate(LocalDate.parse("2026-03-30"));
        seasonal.setSupportingSignals(Map.of("trend", "rising"));
        seasonal.setCreatedAt(OffsetDateTime.parse("2026-03-30T09:05:00Z"));
        seasonal.setUpdatedAt(OffsetDateTime.parse("2026-03-30T09:05:00Z"));
        seasonalOpportunityRepository.save(seasonal);

        org.mockito.Mockito.when(decisionMarketIntelligenceService.snapshot(shopId))
                .thenReturn(new DecisionMarketIntelligenceService.MarketSignalSnapshot(
                        1, 1, 0, 0, 1, 0, 1, 0, 0,
                        new DecisionMarketIntelligenceService.HistoryTrendSignal(
                                DecisionMarketIntelligenceService.TrendDirection.RISING,
                                20, 1, 55, 4
                        ),
                        "1 competitor gap signal scored 55+; 1 competitors are positioned cheaper.",
                        "1 rising seasonal opportunities are active; 1 in-season products are constrained by stock; shop-level analytics history is rising from opens=20/orders=1 to opens=55/orders=4.",
                        List.of("competitor_gap", "cheaper_competitors"),
                        List.of("rising_seasonal", "seasonal_stock_risk", "analytics_history_rising")
                ));
        org.mockito.Mockito.when(decisionMarketIntelligenceService.strategyProfile(
                        org.mockito.ArgumentMatchers.any(DecisionMarketIntelligenceService.MarketSignalSnapshot.class),
                        org.mockito.ArgumentMatchers.any()))
                .thenCallRealMethod();

        String generatedJson = mockMvc.perform(post("/api/shops/{shopId}/strategies/generate", shopId)
                        .header("Authorization", "Bearer " + jwt)
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items", hasSize(greaterThanOrEqualTo(1))))
                .andExpect(jsonPath("$.items[0].supporting_signals.learningInfluenceSummary").exists())
                .andExpect(jsonPath("$.items[0].supporting_signals.competitorInfluenceSummary").exists())
                .andExpect(jsonPath("$.items[0].supporting_signals.marketTrendSummary").exists())
                .andExpect(jsonPath("$.items[0].supporting_signals.merchandisingOpportunitySummary").exists())
                .andExpect(jsonPath("$.items[0].supporting_signals.merchandisingRecommendedNextActionType").exists())
                .andExpect(jsonPath("$.items[0].supporting_signals.planningInfluenceSummary").exists())
                .andExpect(jsonPath("$.items[0].supporting_signals.plannedActionOrder").isArray())
                .andReturn()
                .getResponse()
                .getContentAsString();
        strategyId = objectMapper.readTree(generatedJson).path("items").get(0).path("id").asLong();
    }

    @Test
    void generateListAndDetailStrategies_returnLinkedActionPlans() throws Exception {
        mockMvc.perform(get("/api/shops/{shopId}/strategies", shopId)
                        .header("Authorization", "Bearer " + jwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items", hasSize(greaterThanOrEqualTo(1))))
                .andExpect(jsonPath("$.items[0].action_plans", hasSize(greaterThanOrEqualTo(1))))
                .andExpect(jsonPath("$.items[0].action_plans[0].planning_details.preparationPriorityScore").exists())
                .andExpect(jsonPath("$.items[0].status", is("ACTIVE")));

        mockMvc.perform(get("/api/shops/{shopId}/strategies/{strategyId}", shopId, strategyId)
                        .header("Authorization", "Bearer " + jwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id", is(strategyId.intValue())))
                .andExpect(jsonPath("$.action_plans", hasSize(greaterThanOrEqualTo(1))))
                .andExpect(jsonPath("$.action_plans[0].planning_details.sequencingOrder").exists());

        assertTrue(strategyRepository.countByShop_ShopId(shopId) >= 1);
        assertTrue(strategyActionPlanRepository.countByStrategy_Shop_ShopId(shopId) >= 1);
        assertTrue(actionPlanRepository.countByShop_ShopId(shopId) >= 1);
    }

    @Test
    void generateStrategies_exposesResearchUsageMetadataAndFiltersDisallowedSources() throws Exception {
        seedResearchPolicy();
        seedResearchChunk(
                ResearchSourceType.INTERNAL_DOCUMENT,
                "strategy-guidance.md",
                "Strategy guidance",
                "inventory recovery low stock restock conversion blockers listing optimization seo competitor gaps content images reviews"
        );
        seedResearchChunk(
                ResearchSourceType.APPROVED_MARKET_REFERENCE,
                "https://example.com/blocked-market-reference",
                "Blocked market note",
                "inventory recovery low stock restock conversion blockers listing optimization seo competitor gaps content images reviews"
        );

        String generatedJson = mockMvc.perform(post("/api/shops/{shopId}/strategies/generate", shopId)
                        .header("Authorization", "Bearer " + jwt)
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].supporting_signals.researchRuntimePath", is("STRATEGY_GENERATION")))
                .andExpect(jsonPath("$.items[0].supporting_signals.usedResearchSourceTypes[0]", is("INTERNAL_DOCUMENT")))
                .andReturn()
                .getResponse()
                .getContentAsString();

        assertTrue(generatedJson.contains("Strategy guidance"));
        assertFalse(generatedJson.contains("Blocked market note"));
    }

    @Test
    void listStrategies_supportsTypeStatusAndTimeHorizonFilters() throws Exception {
        WbStrategyEntity archived = new WbStrategyEntity();
        archived.setShop(shopRepository.findById(shopId).orElseThrow());
        archived.setStrategyType(StrategyType.DEFENSIVE);
        archived.setTitle("Archived defensive plan");
        archived.setSummary("Hold activity");
        archived.setPriorityScore(30);
        archived.setRiskLevel(ActionPlanRiskLevel.LOW);
        archived.setTimeHorizon(StrategyTimeHorizon.LONG);
        archived.setFocusProducts(List.of());
        archived.setSupportingSignals(Map.of("seasonalOpportunityCount", 0));
        archived.setStatus(StrategyStatus.ARCHIVED);
        archived.setCreatedAt(OffsetDateTime.parse("2026-03-29T09:00:00Z"));
        archived.setUpdatedAt(OffsetDateTime.parse("2026-03-29T09:00:00Z"));
        strategyRepository.save(archived);

        mockMvc.perform(get("/api/shops/{shopId}/strategies", shopId)
                        .header("Authorization", "Bearer " + jwt)
                        .param("strategyType", StrategyType.DEFENSIVE.name())
                        .param("status", StrategyStatus.ARCHIVED.name())
                        .param("timeHorizon", StrategyTimeHorizon.LONG.name()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items", hasSize(1)))
                .andExpect(jsonPath("$.items[0].title", is("Archived defensive plan")))
                .andExpect(jsonPath("$.items[0].status", is("ARCHIVED")));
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
        entity.setUpdatedAt(OffsetDateTime.parse("2026-03-30T09:00:00Z"));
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
        entity.setUpdatedAt(OffsetDateTime.parse("2026-03-30T09:00:00Z"));
        controlPlaneConfigRepository.save(entity);
    }

    private void seedResearchChunk(ResearchSourceType sourceType,
                                   String sourceReference,
                                   String title,
                                   String chunkText) {
        OffsetDateTime now = OffsetDateTime.parse("2026-03-30T10:00:00Z");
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
        source.setUpdatedAt(now.plusMinutes(sourceType == ResearchSourceType.APPROVED_MARKET_REFERENCE ? 1 : 0));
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
}
