package com.tuandev.wb_agent_be.service;

import com.tuandev.wb_agent_be.domain.dto.action.ActionPlanResponse;
import com.tuandev.wb_agent_be.domain.entity.ActionPlanIntent;
import com.tuandev.wb_agent_be.domain.entity.ActionPlanRiskLevel;
import com.tuandev.wb_agent_be.domain.entity.ActionPlanSourceType;
import com.tuandev.wb_agent_be.domain.entity.ActionPlanStatus;
import com.tuandev.wb_agent_be.domain.entity.ActionExecutionMode;
import com.tuandev.wb_agent_be.domain.entity.ActionTargetType;
import com.tuandev.wb_agent_be.domain.entity.ActionType;
import com.tuandev.wb_agent_be.domain.entity.AdsCandidateType;
import com.tuandev.wb_agent_be.domain.entity.AdsReadinessLevel;
import com.tuandev.wb_agent_be.domain.entity.RecommendationPriority;
import com.tuandev.wb_agent_be.domain.entity.RecommendationStatus;
import com.tuandev.wb_agent_be.domain.entity.SeasonalOpportunityType;
import com.tuandev.wb_agent_be.domain.entity.SeasonalTrendDirection;
import com.tuandev.wb_agent_be.domain.entity.ShopStatus;
import com.tuandev.wb_agent_be.domain.entity.StrategyType;
import com.tuandev.wb_agent_be.domain.entity.UserRole;
import com.tuandev.wb_agent_be.domain.entity.UserStatus;
import com.tuandev.wb_agent_be.domain.entity.WbActionPlanEntity;
import com.tuandev.wb_agent_be.domain.entity.WbAnalyticsProductSnapshotEntity;
import com.tuandev.wb_agent_be.domain.entity.WbShopEntity;
import com.tuandev.wb_agent_be.domain.entity.WbStrategyActionPlanEntity;
import com.tuandev.wb_agent_be.domain.entity.WbStrategyEntity;
import com.tuandev.wb_agent_be.domain.entity.WbUserEntity;
import com.tuandev.wb_agent_be.domain.repository.WbAdsIntelligenceRepository;
import com.tuandev.wb_agent_be.domain.repository.WbAnalyticsProductSnapshotRepository;
import com.tuandev.wb_agent_be.domain.repository.WbCompetitorInsightRepository;
import com.tuandev.wb_agent_be.domain.repository.WbRecommendationRepository;
import com.tuandev.wb_agent_be.domain.repository.WbSeasonalOpportunityRepository;
import com.tuandev.wb_agent_be.domain.repository.WbSeoOpportunityRepository;
import com.tuandev.wb_agent_be.domain.repository.WbStrategyActionPlanRepository;
import com.tuandev.wb_agent_be.domain.repository.WbStrategyRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class StrategyEngineServiceTest {

    @Mock
    private ShopService shopService;
    @Mock
    private InventoryRiskService inventoryRiskService;
    @Mock
    private WbRecommendationRepository recommendationRepository;
    @Mock
    private WbSeoOpportunityRepository seoOpportunityRepository;
    @Mock
    private AdsIntelligenceService adsIntelligenceService;
    @Mock
    private WbAdsIntelligenceRepository adsIntelligenceRepository;
    @Mock
    private SeasonalScoringService seasonalScoringService;
    @Mock
    private WbSeasonalOpportunityRepository seasonalOpportunityRepository;
    @Mock
    private WbCompetitorInsightRepository competitorInsightRepository;
    @Mock
    private WbAnalyticsProductSnapshotRepository analyticsProductSnapshotRepository;
    @Mock
    private DecisionLearningService decisionLearningService;
    @Mock
    private DecisionMarketIntelligenceService decisionMarketIntelligenceService;
    @Mock
    private ResearchAugmentationService researchAugmentationService;
    @Mock
    private MerchandisingDecisionService merchandisingDecisionService;
    @Mock
    private ActionPlanningService actionPlanningService;
    @Mock
    private ActionPlanService actionPlanService;
    @Mock
    private WbStrategyRepository strategyRepository;
    @Mock
    private WbStrategyActionPlanRepository strategyActionPlanRepository;

    @InjectMocks
    private StrategyEngineService strategyEngineService;

    private WbShopEntity shop;

    @BeforeEach
    void setUp() {
        WbUserEntity user = WbUserEntity.builder()
                .userId(4L)
                .email("strategy@test.com")
                .passwordHash("hash")
                .role(UserRole.ROLE_SELLER)
                .status(UserStatus.ACTIVE)
                .build();
        shop = WbShopEntity.builder()
                .shopId(15L)
                .user(user)
                .name("Strategy Shop")
                .status(ShopStatus.ACTIVE)
                .build();

        when(shopService.getOwnedShopOrThrow(4L, 15L)).thenReturn(shop);
        lenient().when(strategyRepository.findAllByShop_ShopIdAndStatus(15L, com.tuandev.wb_agent_be.domain.entity.StrategyStatus.ACTIVE))
                .thenReturn(List.of());
        lenient().when(strategyRepository.save(any(WbStrategyEntity.class))).thenAnswer(invocation -> {
            WbStrategyEntity entity = invocation.getArgument(0);
            if (entity.getId() == null) {
                entity.setId((long) (100 + entity.getStrategyType().ordinal()));
            }
            return entity;
        });
        lenient().when(actionPlanService.createGeneratedActionPlan(any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any()))
                .thenAnswer(invocation -> {
                    WbActionPlanEntity actionPlan = new WbActionPlanEntity();
                    actionPlan.setId(500L + System.nanoTime() % 1000);
                    actionPlan.setShop(shop);
                    actionPlan.setSourceType(invocation.getArgument(1));
                    actionPlan.setIntent(invocation.getArgument(2));
                    actionPlan.setActionType(invocation.getArgument(3));
                    actionPlan.setTargetType(invocation.getArgument(4));
                    actionPlan.setTargetId(invocation.getArgument(5));
                    actionPlan.setTitle(invocation.getArgument(6));
                    actionPlan.setReasonSummary(invocation.getArgument(7));
                    actionPlan.setProposedPayload(invocation.getArgument(8));
                    actionPlan.setRiskLevel(invocation.getArgument(9));
                    actionPlan.setStatus(ActionPlanStatus.PENDING_APPROVAL);
                    actionPlan.setExecutionMode(ActionExecutionMode.MANUAL_ONLY);
                    actionPlan.setPolicyDetails(Map.of("policySource", "BACKEND_EXECUTION_CAPABILITY"));
                    actionPlan.setPlanningDetails(invocation.getArgument(10));
                    actionPlan.setContextDetails(Map.of(
                            "linkedStrategyId", invocation.getArgument(11, WbStrategyEntity.class).getId(),
                            "strategyPosition", invocation.getArgument(12, Integer.class)
                    ));
                    actionPlan.setCreatedAt(OffsetDateTime.parse("2026-03-30T10:00:00Z"));
                    actionPlan.setUpdatedAt(OffsetDateTime.parse("2026-03-30T10:00:00Z"));
                    return actionPlan;
                });
        lenient().when(actionPlanService.toResponse(any(WbActionPlanEntity.class))).thenAnswer(invocation -> {
            WbActionPlanEntity actionPlan = invocation.getArgument(0);
            return new ActionPlanResponse(
                    actionPlan.getId(),
                    actionPlan.getShop().getShopId(),
                    actionPlan.getSourceType(),
                    actionPlan.getIntent(),
                    actionPlan.getActionType(),
                    actionPlan.getTargetType(),
                    actionPlan.getTargetId(),
                    actionPlan.getTitle(),
                    actionPlan.getReasonSummary(),
                    actionPlan.getProposedPayload(),
                    actionPlan.getRiskLevel(),
                    actionPlan.getStatus(),
                    actionPlan.getExecutionMode(),
                    actionPlan.getFailureReason(),
                    actionPlan.getCreatedAt().toString(),
                    actionPlan.getUpdatedAt().toString(),
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    Map.of(),
                    actionPlan.getPolicyDetails(),
                    actionPlan.getPlanningDetails(),
                    actionPlan.getContextDetails()
            );
        });
        lenient().when(strategyActionPlanRepository.findAllByStrategy_IdInOrderByStrategy_IdAscPositionAsc(any()))
                .thenReturn(List.of());
        lenient().when(decisionLearningService.actionTypeSummaryMap(15L)).thenReturn(Map.of());
        lenient().when(decisionLearningService.strategyProfile(any(Map.class), any()))
                .thenReturn(new DecisionLearningService.DecisionLearningProfile(
                        0,
                        0,
                        0,
                        "No strong learning influence from past outcomes.",
                        List.of()
                ));
        lenient().when(decisionMarketIntelligenceService.snapshot(15L))
                .thenReturn(new DecisionMarketIntelligenceService.MarketSignalSnapshot(
                        0, 0, 0, 0, 0, 0, 0, 0, 0,
                        new DecisionMarketIntelligenceService.HistoryTrendSignal(
                                DecisionMarketIntelligenceService.TrendDirection.FLAT,
                                0, 0, 0, 0
                        ),
                        "No strong competitor pressure from persisted competitor intelligence.",
                        "No strong market trend signal from persisted seasonal and analytics history data.",
                        List.of(),
                        List.of()
                ));
        lenient().when(decisionMarketIntelligenceService.strategyProfile(any(DecisionMarketIntelligenceService.MarketSignalSnapshot.class), any()))
                .thenReturn(new DecisionMarketIntelligenceService.DecisionMarketProfile(
                        0,
                        0,
                        0,
                        "No strong competitor pressure from persisted competitor intelligence.",
                        "No strong market trend signal from persisted seasonal and analytics history data.",
                        List.of()
                ));
        lenient().when(researchAugmentationService.retrieveForPath(any(), any()))
                .thenReturn(ResearchAugmentationService.ResearchAugmentationBundle.empty(
                        ResearchAugmentationService.ResearchRuntimePath.STRATEGY_GENERATION,
                        "query"
                ));
        lenient().when(merchandisingDecisionService.strategyProfile(any(), anyInt(), anyList(), any(), any(), any(), any()))
                .thenReturn(new MerchandisingDecisionService.MerchandisingDecisionProfile(
                        0,
                        com.tuandev.wb_agent_be.domain.entity.MerchandisingRiskLevel.LOW,
                        "Merchandising urgency remains bounded.",
                        ActionType.RUN_AI_ANALYSIS,
                        "Validate readiness before broader promotion.",
                        "No strong merchandising influence beyond the base deterministic scoring.",
                        0,
                        List.of(),
                        false,
                        false,
                        false,
                        false
                ));
        lenient().when(actionPlanningService.planStrategyActions(any(), anyInt(), anyList(), any(), any(), any(), any()))
                .thenAnswer(invocation -> {
                    @SuppressWarnings("unchecked")
                    List<ActionPlanningService.CandidateAction> candidates = invocation.getArgument(2);
                    List<ActionPlanningService.PlannedActionResult> planned = new java.util.ArrayList<>();
                    int order = 1;
                    for (ActionPlanningService.CandidateAction candidate : candidates) {
                        planned.add(new ActionPlanningService.PlannedActionResult(
                                candidate,
                                planningDetails(candidate.actionType().name(), order)
                        ));
                        order++;
                    }
                    return new ActionPlanningService.StrategyPlanningProfile(
                            planned,
                            candidates.stream().map(candidate -> candidate.actionType().name()).toList(),
                            "Improve listing quality before promotion-oriented actions, then follow the remaining actions in descending planning priority.",
                            3,
                            List.of("action_type", "policy", "merchandising")
                    );
                });
    }

    private Map<String, Object> planningDetails(String actionName, int order) {
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("preparationPriorityScore", 70 - order);
        details.put("sequencingOrder", order);
        details.put("prerequisiteHint", order == 1 ? null : "Sequence after the higher-priority preparation step.");
        details.put("deferHint", null);
        details.put("planningInfluenceSummary", actionName + " ranked by deterministic planning signals.");
        details.put("planningSignalCount", 3);
        details.put("planningSignalGroups", List.of("action_type", "policy", "merchandising"));
        return details;
    }

    @Test
    void generateStrategies_combinesSignalsIntoPrioritizedPlans() {
        when(inventoryRiskService.listRisksForShop(eq(shop), eq(null), eq(true), eq(com.tuandev.wb_agent_be.domain.dto.inventory.InventoryRiskSort.SCORE_DESC), eq(0), eq(25)))
                .thenReturn(new com.tuandev.wb_agent_be.domain.dto.inventory.InventoryRiskListResponse(
                        List.of(new com.tuandev.wb_agent_be.domain.dto.inventory.InventoryRiskResponse(
                                11L, 9001L, "Low Stock Coat", true,
                                com.tuandev.wb_agent_be.domain.entity.InventoryRiskType.OUT_OF_STOCK,
                                com.tuandev.wb_agent_be.domain.entity.InventoryRiskLevel.CRITICAL,
                                97,
                                "Out of stock",
                                "Restock now",
                                "2026-03-30T10:00:00Z",
                                Map.of("totalUnits", 0)
                        )),
                        0, 25, 1, 1, com.tuandev.wb_agent_be.domain.dto.inventory.InventoryRiskSort.SCORE_DESC
                ));
        when(recommendationRepository.findTopHighlightsByShopIdAndStatus(eq(15L), eq(RecommendationStatus.OPEN), any(PageRequest.class)))
                .thenReturn(List.of(recommendationHighlight(RecommendationPriority.CRITICAL, "Restock now")));
        when(seoOpportunityRepository.findFilteredByShopId(eq(15L), eq(null), eq(null), eq(true), any(PageRequest.class)))
                .thenReturn(new PageImpl<>(List.of()));
        when(adsIntelligenceService.listIntelligence(4L, 15L, null, null, true, com.tuandev.wb_agent_be.domain.dto.ads.AdsIntelligenceSort.SCORE_DESC, 0, 25))
                .thenReturn(new com.tuandev.wb_agent_be.domain.dto.ads.AdsIntelligenceListResponse(
                        List.of(new com.tuandev.wb_agent_be.domain.dto.ads.AdsIntelligenceResponse(
                                1L, 11L, 9001L, "Low Stock Coat", true,
                                AdsCandidateType.DO_NOT_PROMOTE_LOW_STOCK,
                                AdsReadinessLevel.BLOCKED,
                                12,
                                "Blocked by stock",
                                "Restock first",
                                Map.of(),
                                "2026-03-30T10:00:00Z",
                                "2026-03-30T10:00:00Z"
                        )),
                        0, 25, 1, 1, com.tuandev.wb_agent_be.domain.dto.ads.AdsIntelligenceSort.SCORE_DESC
                ));
        when(seasonalScoringService.listOpportunities(4L, 15L, null, null, null, true, com.tuandev.wb_agent_be.domain.dto.seasonal.SeasonalOpportunitySort.SCORE_DESC, 0, 25))
                .thenReturn(new com.tuandev.wb_agent_be.domain.dto.seasonal.SeasonalOpportunityListResponse(
                        List.of(new com.tuandev.wb_agent_be.domain.dto.seasonal.SeasonalOpportunityResponse(
                                3L, 12L, 9002L, "Season Winner", true,
                                SeasonalOpportunityType.IN_SEASON_PUSH,
                                SeasonalTrendDirection.RISING,
                                84,
                                "In season",
                                "Push now",
                                Map.of(),
                                "2026-03-30T10:00:00Z",
                                "2026-03-30T10:00:00Z"
                        )),
                        0, 25, 1, 1, com.tuandev.wb_agent_be.domain.dto.seasonal.SeasonalOpportunitySort.SCORE_DESC
                ));
        when(competitorInsightRepository.findFilteredByShopId(eq(15L), eq(null), eq(null), eq(null), any(PageRequest.class)))
                .thenReturn(new PageImpl<>(List.of()));
        WbAnalyticsProductSnapshotEntity snapshot = new WbAnalyticsProductSnapshotEntity();
        snapshot.setSelectedStartDate(LocalDate.parse("2026-03-01"));
        snapshot.setSelectedEndDate(LocalDate.parse("2026-03-30"));
        snapshot.setCurrency("RUB");
        when(analyticsProductSnapshotRepository.findTopByShop_ShopIdOrderBySelectedEndDateDescIdDesc(15L))
                .thenReturn(Optional.of(snapshot));

        var response = strategyEngineService.generateStrategies(4L, 15L);

        assertEquals(2, response.items().size());
        assertEquals(StrategyType.RECOVERY, response.items().get(0).strategyType());
        assertEquals(StrategyType.GROWTH, response.items().get(1).strategyType());
        assertFalse(response.items().get(1).focusProducts().isEmpty());
        assertTrue(response.items().get(0).supportingSignals().containsKey("merchandisingOpportunitySummary"));
        assertTrue(response.items().get(0).supportingSignals().containsKey("planningInfluenceSummary"));
        assertTrue(response.items().get(0).supportingSignals().containsKey("plannedActionOrder"));
        verify(strategyActionPlanRepository, atLeastOnce()).save(any());
    }

    @Test
    void generateStrategies_addsResearchUsageMetadataWhenApprovedKnowledgeIsRetrieved() {
        when(inventoryRiskService.listRisksForShop(eq(shop), eq(null), eq(true), eq(com.tuandev.wb_agent_be.domain.dto.inventory.InventoryRiskSort.SCORE_DESC), eq(0), eq(25)))
                .thenReturn(new com.tuandev.wb_agent_be.domain.dto.inventory.InventoryRiskListResponse(
                        List.of(new com.tuandev.wb_agent_be.domain.dto.inventory.InventoryRiskResponse(
                                11L, 9001L, "Low Stock Coat", true,
                                com.tuandev.wb_agent_be.domain.entity.InventoryRiskType.OUT_OF_STOCK,
                                com.tuandev.wb_agent_be.domain.entity.InventoryRiskLevel.CRITICAL,
                                97,
                                "Out of stock",
                                "Restock now",
                                "2026-03-30T10:00:00Z",
                                Map.of("totalUnits", 0)
                        )),
                        0, 25, 1, 1, com.tuandev.wb_agent_be.domain.dto.inventory.InventoryRiskSort.SCORE_DESC
                ));
        when(recommendationRepository.findTopHighlightsByShopIdAndStatus(eq(15L), eq(RecommendationStatus.OPEN), any(PageRequest.class)))
                .thenReturn(List.of());
        when(seoOpportunityRepository.findFilteredByShopId(eq(15L), eq(null), eq(null), eq(true), any(PageRequest.class)))
                .thenReturn(new PageImpl<>(List.of()));
        when(adsIntelligenceService.listIntelligence(4L, 15L, null, null, true, com.tuandev.wb_agent_be.domain.dto.ads.AdsIntelligenceSort.SCORE_DESC, 0, 25))
                .thenReturn(new com.tuandev.wb_agent_be.domain.dto.ads.AdsIntelligenceListResponse(List.of(), 0, 25, 0, 0, com.tuandev.wb_agent_be.domain.dto.ads.AdsIntelligenceSort.SCORE_DESC));
        when(seasonalScoringService.listOpportunities(4L, 15L, null, null, null, true, com.tuandev.wb_agent_be.domain.dto.seasonal.SeasonalOpportunitySort.SCORE_DESC, 0, 25))
                .thenReturn(new com.tuandev.wb_agent_be.domain.dto.seasonal.SeasonalOpportunityListResponse(List.of(), 0, 25, 0, 0, com.tuandev.wb_agent_be.domain.dto.seasonal.SeasonalOpportunitySort.SCORE_DESC));
        when(competitorInsightRepository.findFilteredByShopId(eq(15L), eq(null), eq(null), eq(null), any(PageRequest.class)))
                .thenReturn(new PageImpl<>(List.of()));
        when(analyticsProductSnapshotRepository.findTopByShop_ShopIdOrderBySelectedEndDateDescIdDesc(15L)).thenReturn(Optional.empty());
        when(researchAugmentationService.retrieveForPath(eq(ResearchAugmentationService.ResearchRuntimePath.STRATEGY_GENERATION), any()))
                .thenReturn(new ResearchAugmentationService.ResearchAugmentationBundle(
                        "STRATEGY_GENERATION",
                        "inventory recovery",
                        List.of(Map.of("sourceId", 1L, "sourceType", "INTERNAL_DOCUMENT", "title", "STRATEGY_ENGINE.md", "sourceReference", "STRATEGY_ENGINE.md", "chunkIndex", 0)),
                        List.of("INTERNAL_DOCUMENT"),
                        "Approved INTERNAL_DOCUMENT guidance from STRATEGY_ENGINE.md was used as bounded reference context for strategy generation."
                ));

        var response = strategyEngineService.generateStrategies(4L, 15L);

        assertEquals(1, response.items().size());
        Map<String, Object> supportingSignals = response.items().getFirst().supportingSignals();
        assertEquals("STRATEGY_GENERATION", supportingSignals.get("researchRuntimePath"));
        assertEquals(List.of("INTERNAL_DOCUMENT"), supportingSignals.get("usedResearchSourceTypes"));
        assertTrue(response.items().getFirst().summary().contains("bounded reference context for strategy generation"));
    }

    @Test
    void listStrategies_returnsMappedLinkedActionPlans() {
        WbStrategyEntity strategy = new WbStrategyEntity();
        strategy.setId(200L);
        strategy.setShop(shop);
        strategy.setStrategyType(StrategyType.OPTIMIZATION);
        strategy.setTitle("Fix listing gaps");
        strategy.setSummary("Summary");
        strategy.setPriorityScore(70);
        strategy.setRiskLevel(ActionPlanRiskLevel.MEDIUM);
        strategy.setTimeHorizon(com.tuandev.wb_agent_be.domain.entity.StrategyTimeHorizon.MID);
        strategy.setFocusProducts(List.of(Map.of("card_id", 11L, "nm_id", 9001L)));
        strategy.setSupportingSignals(Map.of("seoGapCount", 1));
        strategy.setStatus(com.tuandev.wb_agent_be.domain.entity.StrategyStatus.ACTIVE);
        strategy.setCreatedAt(OffsetDateTime.parse("2026-03-30T10:00:00Z"));
        strategy.setUpdatedAt(OffsetDateTime.parse("2026-03-30T10:00:00Z"));

        WbActionPlanEntity plan = new WbActionPlanEntity();
        plan.setId(300L);
        plan.setShop(shop);
        plan.setSourceType(ActionPlanSourceType.SYSTEM);
        plan.setIntent(ActionPlanIntent.LISTING_OPTIMIZATION);
        plan.setActionType(ActionType.PREPARE_LISTING_UPDATE);
        plan.setTargetType(ActionTargetType.CARD);
        plan.setTargetId(11L);
        plan.setTitle("Prepare listing update");
        plan.setReasonSummary("Reason");
        plan.setProposedPayload(Map.of("cardId", 11L));
        plan.setRiskLevel(ActionPlanRiskLevel.MEDIUM);
        plan.setStatus(ActionPlanStatus.PENDING_APPROVAL);
        plan.setCreatedAt(OffsetDateTime.parse("2026-03-30T10:00:00Z"));
        plan.setUpdatedAt(OffsetDateTime.parse("2026-03-30T10:00:00Z"));

        WbStrategyActionPlanEntity link = new WbStrategyActionPlanEntity();
        link.setStrategy(strategy);
        link.setActionPlan(plan);
        link.setPosition(0);
        link.setCreatedAt(OffsetDateTime.parse("2026-03-30T10:00:00Z"));

        when(strategyRepository.findAllByShop_ShopIdAndStatusOrderByPriorityScoreDescCreatedAtDesc(15L, com.tuandev.wb_agent_be.domain.entity.StrategyStatus.ACTIVE))
                .thenReturn(List.of(strategy));
        when(strategyActionPlanRepository.findAllByStrategy_IdInOrderByStrategy_IdAscPositionAsc(any()))
                .thenReturn(List.of(link));

        var response = strategyEngineService.listStrategies(4L, 15L);

        assertEquals(1, response.items().size());
        assertEquals("Fix listing gaps", response.items().getFirst().title());
        assertEquals(1, response.items().getFirst().actionPlans().size());
        assertEquals("PREPARE_LISTING_UPDATE", response.items().getFirst().actionPlans().getFirst().actionType().name());
        assertNotNull(response.items().getFirst().actionPlans().getFirst().planningDetails());
    }

    @Test
    void generateStrategies_appliesPositiveLearningBiasWithinBounds() {
        when(inventoryRiskService.listRisksForShop(eq(shop), eq(null), eq(true), eq(com.tuandev.wb_agent_be.domain.dto.inventory.InventoryRiskSort.SCORE_DESC), eq(0), eq(25)))
                .thenReturn(new com.tuandev.wb_agent_be.domain.dto.inventory.InventoryRiskListResponse(
                        List.of(new com.tuandev.wb_agent_be.domain.dto.inventory.InventoryRiskResponse(
                                11L, 9001L, "Recovery Coat", true,
                                com.tuandev.wb_agent_be.domain.entity.InventoryRiskType.OUT_OF_STOCK,
                                com.tuandev.wb_agent_be.domain.entity.InventoryRiskLevel.CRITICAL,
                                68,
                                "Out of stock",
                                "Restock",
                                "2026-03-30T10:00:00Z",
                                Map.of()
                        )),
                        0, 25, 1, 1, com.tuandev.wb_agent_be.domain.dto.inventory.InventoryRiskSort.SCORE_DESC
                ));
        when(recommendationRepository.findTopHighlightsByShopIdAndStatus(eq(15L), eq(RecommendationStatus.OPEN), any(PageRequest.class)))
                .thenReturn(List.of());
        when(seoOpportunityRepository.findFilteredByShopId(eq(15L), eq(null), eq(null), eq(true), any(PageRequest.class)))
                .thenReturn(new PageImpl<>(List.of()));
        when(adsIntelligenceService.listIntelligence(4L, 15L, null, null, true, com.tuandev.wb_agent_be.domain.dto.ads.AdsIntelligenceSort.SCORE_DESC, 0, 25))
                .thenReturn(new com.tuandev.wb_agent_be.domain.dto.ads.AdsIntelligenceListResponse(List.of(), 0, 25, 0, 0, com.tuandev.wb_agent_be.domain.dto.ads.AdsIntelligenceSort.SCORE_DESC));
        when(seasonalScoringService.listOpportunities(4L, 15L, null, null, null, true, com.tuandev.wb_agent_be.domain.dto.seasonal.SeasonalOpportunitySort.SCORE_DESC, 0, 25))
                .thenReturn(new com.tuandev.wb_agent_be.domain.dto.seasonal.SeasonalOpportunityListResponse(List.of(), 0, 25, 0, 0, com.tuandev.wb_agent_be.domain.dto.seasonal.SeasonalOpportunitySort.SCORE_DESC));
        when(competitorInsightRepository.findFilteredByShopId(eq(15L), eq(null), eq(null), eq(null), any(PageRequest.class)))
                .thenReturn(new PageImpl<>(List.of()));
        when(analyticsProductSnapshotRepository.findTopByShop_ShopIdOrderBySelectedEndDateDescIdDesc(15L)).thenReturn(Optional.empty());
        when(decisionLearningService.actionTypeSummaryMap(15L)).thenReturn(Map.of());
        when(decisionLearningService.strategyProfile(any(Map.class), any()))
                .thenReturn(new DecisionLearningService.DecisionLearningProfile(
                        4,
                        2,
                        1,
                        "refresh_sync success=100% negative=0% across 3 conclusive outcomes; historically effective.",
                        List.of("REFRESH_SYNC")
                ));
        when(decisionMarketIntelligenceService.strategyProfile(any(DecisionMarketIntelligenceService.MarketSignalSnapshot.class), any()))
                .thenReturn(new DecisionMarketIntelligenceService.DecisionMarketProfile(
                        2,
                        1,
                        2,
                        "1 competitor gap signal scored 55+.",
                        "1 rising seasonal opportunity is active; shop-level analytics history is rising from opens=10/orders=1 to opens=40/orders=4.",
                        List.of("competitor_gap", "rising_seasonal", "analytics_history_rising")
                ));

        var response = strategyEngineService.generateStrategies(4L, 15L);

        assertEquals(1, response.items().size());
        assertEquals(78, response.items().getFirst().priorityScore());
        assertEquals(4, response.items().getFirst().supportingSignals().get("learningBiasApplied"));
        assertEquals(List.of("REFRESH_SYNC"), response.items().getFirst().supportingSignals().get("learningScopesUsed"));
        assertEquals(2, response.items().getFirst().supportingSignals().get("learningConfidenceAdjustment"));
        assertEquals(1, response.items().getFirst().supportingSignals().get("competitorSignalStrength"));
        assertEquals(2, response.items().getFirst().supportingSignals().get("marketTrendSignalStrength"));
        assertTrue(response.items().getFirst().summary().contains("Competitor context:"));
        assertTrue(response.items().getFirst().summary().contains("Market trend:"));
    }

    @Test
    void generateStrategies_appliesNegativeLearningBiasWithinBounds() {
        when(inventoryRiskService.listRisksForShop(eq(shop), eq(null), eq(true), eq(com.tuandev.wb_agent_be.domain.dto.inventory.InventoryRiskSort.SCORE_DESC), eq(0), eq(25)))
                .thenReturn(new com.tuandev.wb_agent_be.domain.dto.inventory.InventoryRiskListResponse(
                        List.of(new com.tuandev.wb_agent_be.domain.dto.inventory.InventoryRiskResponse(
                                11L, 9001L, "Recovery Coat", true,
                                com.tuandev.wb_agent_be.domain.entity.InventoryRiskType.OUT_OF_STOCK,
                                com.tuandev.wb_agent_be.domain.entity.InventoryRiskLevel.CRITICAL,
                                68,
                                "Out of stock",
                                "Restock",
                                "2026-03-30T10:00:00Z",
                                Map.of()
                        )),
                        0, 25, 1, 1, com.tuandev.wb_agent_be.domain.dto.inventory.InventoryRiskSort.SCORE_DESC
                ));
        when(recommendationRepository.findTopHighlightsByShopIdAndStatus(eq(15L), eq(RecommendationStatus.OPEN), any(PageRequest.class)))
                .thenReturn(List.of());
        when(seoOpportunityRepository.findFilteredByShopId(eq(15L), eq(null), eq(null), eq(true), any(PageRequest.class)))
                .thenReturn(new PageImpl<>(List.of()));
        when(adsIntelligenceService.listIntelligence(4L, 15L, null, null, true, com.tuandev.wb_agent_be.domain.dto.ads.AdsIntelligenceSort.SCORE_DESC, 0, 25))
                .thenReturn(new com.tuandev.wb_agent_be.domain.dto.ads.AdsIntelligenceListResponse(List.of(), 0, 25, 0, 0, com.tuandev.wb_agent_be.domain.dto.ads.AdsIntelligenceSort.SCORE_DESC));
        when(seasonalScoringService.listOpportunities(4L, 15L, null, null, null, true, com.tuandev.wb_agent_be.domain.dto.seasonal.SeasonalOpportunitySort.SCORE_DESC, 0, 25))
                .thenReturn(new com.tuandev.wb_agent_be.domain.dto.seasonal.SeasonalOpportunityListResponse(List.of(), 0, 25, 0, 0, com.tuandev.wb_agent_be.domain.dto.seasonal.SeasonalOpportunitySort.SCORE_DESC));
        when(competitorInsightRepository.findFilteredByShopId(eq(15L), eq(null), eq(null), eq(null), any(PageRequest.class)))
                .thenReturn(new PageImpl<>(List.of()));
        when(analyticsProductSnapshotRepository.findTopByShop_ShopIdOrderBySelectedEndDateDescIdDesc(15L)).thenReturn(Optional.empty());
        when(decisionLearningService.actionTypeSummaryMap(15L)).thenReturn(Map.of());
        when(decisionLearningService.strategyProfile(any(Map.class), any()))
                .thenReturn(new DecisionLearningService.DecisionLearningProfile(
                        -4,
                        -2,
                        1,
                        "refresh_sync success=0% negative=67% across 3 conclusive outcomes; historically weak.",
                        List.of("REFRESH_SYNC")
                ));
        when(decisionMarketIntelligenceService.strategyProfile(any(DecisionMarketIntelligenceService.MarketSignalSnapshot.class), any()))
                .thenReturn(new DecisionMarketIntelligenceService.DecisionMarketProfile(
                        0,
                        0,
                        0,
                        "No strong competitor pressure from persisted competitor intelligence.",
                        "No strong market trend signal from persisted seasonal and analytics history data.",
                        List.of()
                ));

        var response = strategyEngineService.generateStrategies(4L, 15L);

        assertEquals(1, response.items().size());
        assertEquals(68, response.items().getFirst().priorityScore());
        assertEquals(-4, response.items().getFirst().supportingSignals().get("learningBiasApplied"));
        assertEquals(-2, response.items().getFirst().supportingSignals().get("learningConfidenceAdjustment"));
    }

    private WbRecommendationRepository.RecommendationHighlightProjection recommendationHighlight(RecommendationPriority priority, String title) {
        return new WbRecommendationRepository.RecommendationHighlightProjection() {
            @Override
            public Long getId() {
                return 51L;
            }

            @Override
            public com.tuandev.wb_agent_be.domain.entity.AiAnalysisIntent getIntent() {
                return com.tuandev.wb_agent_be.domain.entity.AiAnalysisIntent.INVENTORY_HEALTH;
            }

            @Override
            public RecommendationPriority getPriority() {
                return priority;
            }

            @Override
            public com.tuandev.wb_agent_be.domain.entity.AiRiskLevel getRiskLevel() {
                return com.tuandev.wb_agent_be.domain.entity.AiRiskLevel.HIGH;
            }

            @Override
            public String getTitle() {
                return title;
            }

            @Override
            public String getSummary() {
                return "summary";
            }

            @Override
            public String getReason() {
                return "reason";
            }

            @Override
            public String getSuggestedAction() {
                return "action";
            }

            @Override
            public OffsetDateTime getCreatedAt() {
                return OffsetDateTime.parse("2026-03-30T10:00:00Z");
            }
        };
    }
}
