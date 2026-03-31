package com.tuandev.wb_agent_be;

import com.tuandev.wb_agent_be.domain.entity.AiAnalysisIntent;
import com.tuandev.wb_agent_be.domain.entity.AiRiskLevel;
import com.tuandev.wb_agent_be.domain.entity.RecommendationPriority;
import com.tuandev.wb_agent_be.domain.entity.RecommendationStatus;
import com.tuandev.wb_agent_be.domain.entity.WbAiAnalysisRequestEntity;
import com.tuandev.wb_agent_be.domain.entity.WbAiRecommendationEntity;
import com.tuandev.wb_agent_be.domain.entity.WbRecommendationEntity;
import com.tuandev.wb_agent_be.domain.entity.WbShopEntity;
import com.tuandev.wb_agent_be.domain.entity.WbStrategyEntity;
import com.tuandev.wb_agent_be.domain.repository.WbCardRepository;
import com.tuandev.wb_agent_be.domain.repository.WbRecommendationRepository;
import com.tuandev.wb_agent_be.domain.repository.WbStrategyRepository;
import com.tuandev.wb_agent_be.service.MerchandisingDecisionService;
import com.tuandev.wb_agent_be.service.RecommendationService;
import com.tuandev.wb_agent_be.service.ResearchAugmentationService;
import com.tuandev.wb_agent_be.service.ShopService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.server.ResponseStatusException;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.lenient;

@ExtendWith(MockitoExtension.class)
class RecommendationServiceTest {

    @Mock
    private ShopService shopService;

    @Mock
    private WbRecommendationRepository recommendationRepository;
    @Mock
    private WbStrategyRepository strategyRepository;
    @Mock
    private WbCardRepository cardRepository;

    @Mock
    private com.tuandev.wb_agent_be.service.DecisionLearningService decisionLearningService;
    @Mock
    private com.tuandev.wb_agent_be.service.DecisionMarketIntelligenceService decisionMarketIntelligenceService;
    @Mock
    private ResearchAugmentationService researchAugmentationService;
    @Mock
    private MerchandisingDecisionService merchandisingDecisionService;

    private RecommendationService recommendationService;

    @BeforeEach
    void setUp() {
        recommendationService = new RecommendationService(
                shopService,
                recommendationRepository,
                strategyRepository,
                cardRepository,
                decisionLearningService,
                decisionMarketIntelligenceService,
                researchAugmentationService,
                merchandisingDecisionService
        );
        lenient().when(strategyRepository.findAllByShop_ShopIdAndStatusOrderByPriorityScoreDescCreatedAtDesc(anyLong(), any()))
                .thenReturn(List.of());
        lenient().when(researchAugmentationService.retrieveForPath(any(), anyString()))
                .thenReturn(new ResearchAugmentationService.ResearchAugmentationBundle(
                        ResearchAugmentationService.ResearchRuntimePath.RECOMMENDATION_GENERATION.name(),
                        "query",
                        List.of(),
                        List.of(),
                        null
                ));
        lenient().when(merchandisingDecisionService.recommendationProfile(any(), any(), anyInt(), any(), any(), any(), any()))
                .thenReturn(new MerchandisingDecisionService.MerchandisingDecisionProfile(
                        0,
                        com.tuandev.wb_agent_be.domain.entity.MerchandisingRiskLevel.LOW,
                        "Merchandising signal remains limited.",
                        com.tuandev.wb_agent_be.domain.entity.ActionType.RUN_AI_ANALYSIS,
                        "Review merchandising readiness before broader action.",
                        "No strong merchandising influence beyond the base deterministic scoring.",
                        0,
                        List.of(),
                        false,
                        false,
                        false,
                        false
                ));
    }

    @Test
    void createRecommendations_mapsMultipleItemsWithPriorityAndStatus() {
        WbShopEntity shop = new WbShopEntity();
        shop.setShopId(10L);

        WbAiAnalysisRequestEntity analysisRequest = new WbAiAnalysisRequestEntity();
        analysisRequest.setId(11L);
        analysisRequest.setIntent(AiAnalysisIntent.INVENTORY_HEALTH);

        WbAiRecommendationEntity aiRecommendation = new WbAiRecommendationEntity();
        aiRecommendation.setId(12L);
        aiRecommendation.setSummary("Inventory risk is elevated.");
        aiRecommendation.setRiskLevel(AiRiskLevel.HIGH);
        aiRecommendation.setKeyFindings(List.of("All tracked units are out of stock", "Low inventory coverage"));
        aiRecommendation.setReasons(List.of("Stockout across key sizes", "No safety stock buffer"));
        aiRecommendation.setSuggestedActions(List.of("Restock the core assortment", "Pause ads until stock returns"));
        aiRecommendation.setGeneratedAt(OffsetDateTime.parse("2026-03-29T08:30:00Z"));

        when(recommendationRepository.saveAll(anyList())).thenAnswer(invocation -> invocation.getArgument(0));
        when(recommendationRepository.findFirstByShop_ShopIdAndDedupeKeyAndStatusInOrderByCreatedAtAsc(anyLong(), anyString(), anyList()))
                .thenReturn(Optional.empty());
        when(decisionLearningService.recommendationProfile(10L, AiAnalysisIntent.INVENTORY_HEALTH))
                .thenReturn(new com.tuandev.wb_agent_be.service.DecisionLearningService.DecisionLearningProfile(
                        0, 0, 0, "No strong learning influence from past outcomes.", List.of()
                ));
        when(decisionMarketIntelligenceService.recommendationProfile(10L, AiAnalysisIntent.INVENTORY_HEALTH))
                .thenReturn(new com.tuandev.wb_agent_be.service.DecisionMarketIntelligenceService.DecisionMarketProfile(
                        0, 0, 0, "No strong competitor pressure from persisted competitor intelligence.",
                        "No strong market trend signal from persisted seasonal and analytics history data.", List.of()
                ));

        List<WbRecommendationEntity> saved = recommendationService.createRecommendations(shop, analysisRequest, aiRecommendation);

        ArgumentCaptor<List<WbRecommendationEntity>> captor = ArgumentCaptor.forClass(List.class);
        verify(recommendationRepository).saveAll(captor.capture());
        List<WbRecommendationEntity> captured = captor.getValue();

        assertEquals(2, saved.size());
        assertEquals(2, captured.size());
        assertTrue(captured.stream().allMatch(recommendation -> recommendation.getStatus() == RecommendationStatus.OPEN));
        assertTrue(captured.stream().allMatch(recommendation -> recommendation.getPriority() == RecommendationPriority.CRITICAL));
        assertTrue(captured.stream().allMatch(recommendation -> recommendation.getDedupeKey() != null));
        assertTrue(captured.stream().allMatch(recommendation -> recommendation.getUpdatedAt() != null));
        assertTrue(captured.stream().allMatch(recommendation -> recommendation.getMerchandisingDetails() != null));
        assertEquals("Restock the core assortment", captured.getFirst().getSuggestedAction());
        assertTrue(captured.getFirst().getTitle().startsWith("Inventory health:"));
    }

    @Test
    void createRecommendations_reusesExistingUnresolvedRecommendationInsteadOfDuplicating() {
        WbShopEntity shop = new WbShopEntity();
        shop.setShopId(10L);

        WbAiAnalysisRequestEntity analysisRequest = new WbAiAnalysisRequestEntity();
        analysisRequest.setId(11L);
        analysisRequest.setIntent(AiAnalysisIntent.INVENTORY_HEALTH);

        WbAiRecommendationEntity aiRecommendation = new WbAiRecommendationEntity();
        aiRecommendation.setId(12L);
        aiRecommendation.setSummary("Inventory risk is elevated.");
        aiRecommendation.setRiskLevel(AiRiskLevel.HIGH);
        aiRecommendation.setKeyFindings(List.of("All tracked units are out of stock"));
        aiRecommendation.setReasons(List.of("Stockout across key sizes"));
        aiRecommendation.setSuggestedActions(List.of("Restock the core assortment"));
        aiRecommendation.setGeneratedAt(OffsetDateTime.parse("2026-03-29T08:30:00Z"));

        WbRecommendationEntity existing = new WbRecommendationEntity();
        existing.setId(91L);
        existing.setShop(shop);
        existing.setStatus(RecommendationStatus.ACKNOWLEDGED);
        existing.setCreatedAt(OffsetDateTime.parse("2026-03-28T08:30:00Z"));

        when(recommendationRepository.findFirstByShop_ShopIdAndDedupeKeyAndStatusInOrderByCreatedAtAsc(anyLong(), anyString(), anyList()))
                .thenReturn(Optional.of(existing));
        when(recommendationRepository.saveAll(anyList())).thenAnswer(invocation -> invocation.getArgument(0));
        when(decisionLearningService.recommendationProfile(10L, AiAnalysisIntent.INVENTORY_HEALTH))
                .thenReturn(new com.tuandev.wb_agent_be.service.DecisionLearningService.DecisionLearningProfile(
                        0, 0, 0, "No strong learning influence from past outcomes.", List.of()
                ));
        when(decisionMarketIntelligenceService.recommendationProfile(10L, AiAnalysisIntent.INVENTORY_HEALTH))
                .thenReturn(new com.tuandev.wb_agent_be.service.DecisionMarketIntelligenceService.DecisionMarketProfile(
                        0, 0, 0, "No strong competitor pressure from persisted competitor intelligence.",
                        "No strong market trend signal from persisted seasonal and analytics history data.", List.of()
                ));

        List<WbRecommendationEntity> saved = recommendationService.createRecommendations(shop, analysisRequest, aiRecommendation);

        assertEquals(1, saved.size());
        assertEquals(91L, saved.getFirst().getId());
        assertEquals(RecommendationStatus.ACKNOWLEDGED, saved.getFirst().getStatus());
        assertEquals("Restock the core assortment", saved.getFirst().getSuggestedAction());
        assertNotNull(saved.getFirst().getUpdatedAt());
    }

    @Test
    void createRecommendations_appliesLearningAdjustmentAndExplanation() {
        WbShopEntity shop = new WbShopEntity();
        shop.setShopId(10L);

        WbAiAnalysisRequestEntity analysisRequest = new WbAiAnalysisRequestEntity();
        analysisRequest.setId(11L);
        analysisRequest.setIntent(AiAnalysisIntent.INVENTORY_HEALTH);

        WbAiRecommendationEntity aiRecommendation = new WbAiRecommendationEntity();
        aiRecommendation.setId(12L);
        aiRecommendation.setSummary("Inventory pressure is moderate.");
        aiRecommendation.setRiskLevel(AiRiskLevel.MEDIUM);
        aiRecommendation.setKeyFindings(List.of("Inventory is tightening"));
        aiRecommendation.setReasons(List.of("Core sizes are moving faster"));
        aiRecommendation.setSuggestedActions(List.of("Restock the best-selling sizes"));
        aiRecommendation.setGeneratedAt(OffsetDateTime.parse("2026-03-29T08:30:00Z"));

        when(recommendationRepository.saveAll(anyList())).thenAnswer(invocation -> invocation.getArgument(0));
        when(recommendationRepository.findFirstByShop_ShopIdAndDedupeKeyAndStatusInOrderByCreatedAtAsc(anyLong(), anyString(), anyList()))
                .thenReturn(Optional.empty());
        when(decisionLearningService.recommendationProfile(10L, AiAnalysisIntent.INVENTORY_HEALTH))
                .thenReturn(new com.tuandev.wb_agent_be.service.DecisionLearningService.DecisionLearningProfile(
                        1,
                        2,
                        1,
                        "ack_recommendation success=80% negative=0% across 5 conclusive outcomes; historically effective.",
                        List.of("ACK_RECOMMENDATION")
                ));
        when(decisionMarketIntelligenceService.recommendationProfile(10L, AiAnalysisIntent.INVENTORY_HEALTH))
                .thenReturn(new com.tuandev.wb_agent_be.service.DecisionMarketIntelligenceService.DecisionMarketProfile(
                        1,
                        1,
                        2,
                        "2 competitors are positioned cheaper.",
                        "1 in-season product is constrained by stock; shop-level analytics history is rising from opens=10/orders=1 to opens=40/orders=4.",
                        List.of("cheaper_competitors", "seasonal_stock_risk", "analytics_history_rising")
                ));
        when(merchandisingDecisionService.recommendationProfile(any(), any(), anyInt(), any(), any(), any(), any()))
                .thenReturn(new MerchandisingDecisionService.MerchandisingDecisionProfile(
                        1,
                        com.tuandev.wb_agent_be.domain.entity.MerchandisingRiskLevel.HIGH,
                        "Inventory health: current trend data supports earlier merchandising attention.",
                        com.tuandev.wb_agent_be.domain.entity.ActionType.PREPARE_LISTING_UPDATE,
                        "Sequence merchandising fixes before new growth actions.",
                        "Competitor pressure mattered; market trend mattered; learning history mattered; signal groups used: strategy_signals, learning, competitor, market_trend.",
                        4,
                        List.of("strategy_signals", "learning", "competitor", "market_trend"),
                        true,
                        true,
                        true,
                        false
                ));
        WbStrategyEntity activeStrategy = new WbStrategyEntity();
        activeStrategy.setStrategyType(com.tuandev.wb_agent_be.domain.entity.StrategyType.RECOVERY);
        when(strategyRepository.findAllByShop_ShopIdAndStatusOrderByPriorityScoreDescCreatedAtDesc(10L, com.tuandev.wb_agent_be.domain.entity.StrategyStatus.ACTIVE))
                .thenReturn(List.of(activeStrategy));

        List<WbRecommendationEntity> saved = recommendationService.createRecommendations(shop, analysisRequest, aiRecommendation);

        assertEquals(1, saved.size());
        assertEquals(RecommendationPriority.CRITICAL, saved.getFirst().getPriority());
        assertEquals(2, saved.getFirst().getLearningConfidenceAdjustment());
        assertEquals(1, saved.getFirst().getLearningSignalCount());
        assertTrue(saved.getFirst().getReason().contains("Learning influence:"));
        assertTrue(saved.getFirst().getReason().contains("Competitor context:"));
        assertTrue(saved.getFirst().getReason().contains("Market trend:"));
        assertEquals(1, saved.getFirst().getCompetitorSignalStrength());
        assertEquals(2, saved.getFirst().getMarketTrendSignalStrength());
        assertEquals("HIGH", saved.getFirst().getMerchandisingDetails().get("merchandisingRiskLevel"));
        assertEquals("PREPARE_LISTING_UPDATE", saved.getFirst().getMerchandisingDetails().get("merchandisingRecommendedNextActionType"));
    }

    @Test
    void completeRecommendation_rejectsInvalidTransition() {
        WbShopEntity shop = new WbShopEntity();
        shop.setShopId(10L);
        when(shopService.getOwnedShopOrThrow(7L, 10L)).thenReturn(shop);

        WbRecommendationEntity recommendation = new WbRecommendationEntity();
        recommendation.setId(100L);
        recommendation.setStatus(RecommendationStatus.OPEN);
        recommendation.setCreatedAt(OffsetDateTime.parse("2026-03-29T08:00:00Z"));
        recommendation.setUpdatedAt(OffsetDateTime.parse("2026-03-29T08:00:00Z"));

        when(recommendationRepository.findByIdAndShop_ShopId(100L, 10L)).thenReturn(Optional.of(recommendation));

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> recommendationService.completeRecommendation(7L, 10L, 100L)
        );

        assertEquals(409, exception.getStatusCode().value());
    }
}
