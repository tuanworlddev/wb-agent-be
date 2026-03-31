package com.tuandev.wb_agent_be.service;

import com.tuandev.wb_agent_be.domain.entity.ActionType;
import com.tuandev.wb_agent_be.domain.entity.AiAnalysisIntent;
import com.tuandev.wb_agent_be.domain.entity.LearningScopeType;
import com.tuandev.wb_agent_be.domain.entity.WbLearningSummaryEntity;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.OffsetDateTime;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DecisionLearningServiceTest {

    @Mock
    private LearningSummaryService learningSummaryService;

    private DecisionLearningService service;

    @BeforeEach
    void setUp() {
        service = new DecisionLearningService(learningSummaryService);
    }

    @Test
    void strategyProfile_usesBoundedDeterministicActionLearning() {
        when(learningSummaryService.refreshActionTypeSummaryMapForShop(19L)).thenReturn(Map.of(
                ActionType.REFRESH_SYNC, summary(ActionType.REFRESH_SYNC.name(), 4, 0, 0, Map.of("riskImprovedRate", 0.75D)),
                ActionType.RUN_AI_ANALYSIS, summary(ActionType.RUN_AI_ANALYSIS.name(), 0, 1, 3, Map.of())
        ));

        DecisionLearningService.DecisionLearningProfile profile = service.strategyProfile(
                19L,
                java.util.List.of(ActionType.REFRESH_SYNC, ActionType.RUN_AI_ANALYSIS)
        );

        assertEquals(0, profile.priorityAdjustment());
        assertEquals(0, profile.confidenceAdjustment());
        assertEquals(2, profile.signalCount());
        assertTrue(profile.influenceSummary().contains("historically effective"));
        assertTrue(profile.influenceSummary().contains("historically weak"));
    }

    @Test
    void recommendationProfile_prefersMappedActionLearningAndStaysBounded() {
        when(learningSummaryService.refreshActionTypeSummaryMapForShop(23L)).thenReturn(Map.of(
                ActionType.ACK_RECOMMENDATION, summary(ActionType.ACK_RECOMMENDATION.name(), 4, 1, 0, Map.of("avgDeltaOrderCount", 2.0D)),
                ActionType.RUN_AI_ANALYSIS, summary(ActionType.RUN_AI_ANALYSIS.name(), 3, 0, 0, Map.of())
        ));

        DecisionLearningService.DecisionLearningProfile profile = service.recommendationProfile(23L, AiAnalysisIntent.INVENTORY_HEALTH);

        assertEquals(1, profile.priorityAdjustment());
        assertEquals(2, profile.confidenceAdjustment());
        assertEquals(2, profile.signalCount());
        assertTrue(profile.influenceSummary().contains("average order-count delta remained positive"));
    }

    private WbLearningSummaryEntity summary(String key,
                                            int successCount,
                                            int noEffectCount,
                                            int negativeCount,
                                            Map<String, Object> avgDeltaSummary) {
        WbLearningSummaryEntity entity = new WbLearningSummaryEntity();
        entity.setScopeType(LearningScopeType.ACTION_TYPE);
        entity.setScopeKey(key);
        entity.setSuccessCount(successCount);
        entity.setNoEffectCount(noEffectCount);
        entity.setNegativeCount(negativeCount);
        entity.setInconclusiveCount(0);
        int conclusive = successCount + noEffectCount + negativeCount;
        entity.setSuccessRate(conclusive == 0 ? 0D : (double) successCount / conclusive);
        entity.setNegativeRate(conclusive == 0 ? 0D : (double) negativeCount / conclusive);
        entity.setAvgDeltaSummary(avgDeltaSummary);
        entity.setUpdatedAt(OffsetDateTime.parse("2026-03-31T00:00:00Z"));
        return entity;
    }
}
