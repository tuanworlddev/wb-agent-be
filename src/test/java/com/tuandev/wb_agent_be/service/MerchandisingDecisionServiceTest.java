package com.tuandev.wb_agent_be.service;

import com.tuandev.wb_agent_be.domain.entity.ActionType;
import com.tuandev.wb_agent_be.domain.entity.AiAnalysisIntent;
import com.tuandev.wb_agent_be.domain.entity.MerchandisingRiskLevel;
import com.tuandev.wb_agent_be.domain.entity.RecommendationPriority;
import com.tuandev.wb_agent_be.domain.entity.StrategyType;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MerchandisingDecisionServiceTest {

    private final MerchandisingDecisionService service = new MerchandisingDecisionService();

    @Test
    void strategyProfile_combinesSignalGroupsIntoBoundedDecision() {
        MerchandisingDecisionService.MerchandisingDecisionProfile profile = service.strategyProfile(
                StrategyType.OPTIMIZATION,
                3,
                List.of(Map.of("nm_id", 101L), Map.of("nm_id", 102L)),
                List.of(ActionType.PREPARE_LISTING_UPDATE, ActionType.RUN_AI_ANALYSIS),
                new DecisionLearningService.DecisionLearningProfile(
                        4, 2, 2, "Historically effective.", List.of("RUN_AI_ANALYSIS", "PREPARE_LISTING_UPDATE")
                ),
                new DecisionMarketIntelligenceService.DecisionMarketProfile(
                        2, 2, 2, "Competitors are stronger.", "Demand is rising.", List.of("competitor_gap", "rising_seasonal")
                ),
                new ResearchAugmentationService.ResearchAugmentationBundle(
                        "STRATEGY_GENERATION",
                        "listing optimization",
                        List.of(Map.of("sourceId", 1L)),
                        List.of("INTERNAL_DOCUMENT"),
                        "Approved internal guidance contributed."
                )
        );

        assertEquals(2, profile.priorityAdjustment());
        assertEquals(MerchandisingRiskLevel.HIGH, profile.riskLevel());
        assertEquals(ActionType.PREPARE_LISTING_UPDATE, profile.recommendedNextActionType());
        assertTrue(profile.influenceSummary().contains("Competitor pressure mattered"));
        assertTrue(profile.influenceSummary().contains("approved research context contributed"));
    }

    @Test
    void recommendationProfile_prefersListingBeforePromotionWhenOptimizationPressureExists() {
        MerchandisingDecisionService.MerchandisingDecisionProfile profile = service.recommendationProfile(
                AiAnalysisIntent.AD_CANDIDATES,
                RecommendationPriority.HIGH,
                1,
                StrategyType.OPTIMIZATION,
                new DecisionLearningService.DecisionLearningProfile(
                        0, 0, 0, "No strong learning influence from past outcomes.", List.of()
                ),
                new DecisionMarketIntelligenceService.DecisionMarketProfile(
                        1, 2, 1, "Competitors have stronger listing proof.", "No strong market signal.", List.of("stronger_competitors")
                ),
                ResearchAugmentationService.ResearchAugmentationBundle.empty(
                        ResearchAugmentationService.ResearchRuntimePath.RECOMMENDATION_GENERATION,
                        "ad candidates merchandising"
                )
        );

        assertEquals(-1, profile.priorityAdjustment());
        assertEquals(ActionType.PREPARE_LISTING_UPDATE, profile.recommendedNextActionType());
        assertTrue(profile.sequencingHint().contains("listing"));
    }
}
