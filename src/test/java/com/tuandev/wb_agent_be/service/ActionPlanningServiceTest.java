package com.tuandev.wb_agent_be.service;

import com.tuandev.wb_agent_be.domain.entity.ActionExecutionMode;
import com.tuandev.wb_agent_be.domain.entity.ActionPlanIntent;
import com.tuandev.wb_agent_be.domain.entity.ActionPlanRiskLevel;
import com.tuandev.wb_agent_be.domain.entity.ActionTargetType;
import com.tuandev.wb_agent_be.domain.entity.ActionType;
import com.tuandev.wb_agent_be.domain.entity.AutopilotPolicyDomain;
import com.tuandev.wb_agent_be.domain.entity.AutopilotPolicySource;
import com.tuandev.wb_agent_be.domain.entity.AutopilotTier;
import com.tuandev.wb_agent_be.domain.entity.MerchandisingRiskLevel;
import com.tuandev.wb_agent_be.domain.entity.StrategyType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ActionPlanningServiceTest {

    @Mock
    private AutopilotPolicyService autopilotPolicyService;

    private ActionPlanningService service;

    @BeforeEach
    void setUp() {
        service = new ActionPlanningService(autopilotPolicyService);
        lenient().when(autopilotPolicyService.resolve(ActionType.PREPARE_LISTING_UPDATE, ActionPlanRiskLevel.MEDIUM))
                .thenReturn(decision(ActionExecutionMode.MANUAL_ONLY, AutopilotPolicySource.BACKEND_EXECUTION_CAPABILITY));
        lenient().when(autopilotPolicyService.resolve(ActionType.PREPARE_ADS_STRATEGY, ActionPlanRiskLevel.MEDIUM))
                .thenReturn(decision(ActionExecutionMode.MANUAL_ONLY, AutopilotPolicySource.BACKEND_EXECUTION_CAPABILITY));
        lenient().when(autopilotPolicyService.resolve(ActionType.RUN_AI_ANALYSIS, ActionPlanRiskLevel.MEDIUM))
                .thenReturn(decision(ActionExecutionMode.APPROVAL_REQUIRED, AutopilotPolicySource.RISK_LEVEL_APPROVAL_REQUIRED));
        lenient().when(autopilotPolicyService.resolve(ActionType.REFRESH_SYNC, ActionPlanRiskLevel.LOW))
                .thenReturn(decision(ActionExecutionMode.AUTO_EXECUTABLE, AutopilotPolicySource.ACTION_TYPE_AUTO_EXECUTE));
    }

    @Test
    void planStrategyActions_sequencesListingWorkBeforeAdsWork() {
        ActionPlanningService.StrategyPlanningProfile profile = service.planStrategyActions(
                StrategyType.OPTIMIZATION,
                2,
                List.of(
                        candidate(ActionType.PREPARE_ADS_STRATEGY, ActionPlanRiskLevel.MEDIUM),
                        candidate(ActionType.PREPARE_LISTING_UPDATE, ActionPlanRiskLevel.MEDIUM)
                ),
                new DecisionLearningService.DecisionLearningProfile(2, 1, 1, "Positive learning", List.of("PREPARE_LISTING_UPDATE")),
                new DecisionMarketIntelligenceService.DecisionMarketProfile(1, 1, 0, "Competitor pressure", "No market trend", List.of("competitor_gap")),
                new MerchandisingDecisionService.MerchandisingDecisionProfile(
                        1,
                        MerchandisingRiskLevel.HIGH,
                        "Improve listing first.",
                        ActionType.PREPARE_LISTING_UPDATE,
                        "Improve listing before promotion.",
                        "Merchandising supports listing-first sequencing.",
                        3,
                        List.of("merchandising", "competitor", "learning"),
                        true,
                        false,
                        true,
                        false
                ),
                ResearchAugmentationService.ResearchAugmentationBundle.empty(
                        ResearchAugmentationService.ResearchRuntimePath.STRATEGY_GENERATION,
                        "listing optimization"
                )
        );

        assertEquals(List.of("PREPARE_LISTING_UPDATE", "PREPARE_ADS_STRATEGY"), profile.recommendedActionTypeOrder());
        assertEquals(1, profile.actions().getFirst().planningDetails().get("sequencingOrder"));
        assertEquals("Prepare listing improvements before promotion changes.",
                profile.actions().get(1).planningDetails().get("prerequisiteHint"));
        assertTrue(profile.influenceSummary().contains("Improve listing quality before promotion-oriented actions"));
    }

    @Test
    void planStrategyActions_isDeterministicForSameInputs() {
        List<ActionPlanningService.CandidateAction> candidates = List.of(
                candidate(ActionType.REFRESH_SYNC, ActionPlanRiskLevel.LOW),
                candidate(ActionType.RUN_AI_ANALYSIS, ActionPlanRiskLevel.MEDIUM)
        );

        ActionPlanningService.StrategyPlanningProfile first = service.planStrategyActions(
                StrategyType.RECOVERY,
                1,
                candidates,
                new DecisionLearningService.DecisionLearningProfile(0, 0, 0, "No learning", List.of()),
                new DecisionMarketIntelligenceService.DecisionMarketProfile(1, 0, 1, "No competitor pressure", "Rising trend", List.of("analytics_history_rising")),
                new MerchandisingDecisionService.MerchandisingDecisionProfile(
                        0,
                        MerchandisingRiskLevel.MEDIUM,
                        "Recovery path remains bounded.",
                        ActionType.REFRESH_SYNC,
                        "Refresh before deeper analysis.",
                        "Merchandising favors fresh sync first.",
                        2,
                        List.of("merchandising", "market_trend"),
                        false,
                        true,
                        false,
                        false
                ),
                ResearchAugmentationService.ResearchAugmentationBundle.empty(
                        ResearchAugmentationService.ResearchRuntimePath.STRATEGY_GENERATION,
                        "inventory recovery"
                )
        );

        ActionPlanningService.StrategyPlanningProfile second = service.planStrategyActions(
                StrategyType.RECOVERY,
                1,
                candidates,
                new DecisionLearningService.DecisionLearningProfile(0, 0, 0, "No learning", List.of()),
                new DecisionMarketIntelligenceService.DecisionMarketProfile(1, 0, 1, "No competitor pressure", "Rising trend", List.of("analytics_history_rising")),
                new MerchandisingDecisionService.MerchandisingDecisionProfile(
                        0,
                        MerchandisingRiskLevel.MEDIUM,
                        "Recovery path remains bounded.",
                        ActionType.REFRESH_SYNC,
                        "Refresh before deeper analysis.",
                        "Merchandising favors fresh sync first.",
                        2,
                        List.of("merchandising", "market_trend"),
                        false,
                        true,
                        false,
                        false
                ),
                ResearchAugmentationService.ResearchAugmentationBundle.empty(
                        ResearchAugmentationService.ResearchRuntimePath.STRATEGY_GENERATION,
                        "inventory recovery"
                )
        );

        assertEquals(first.recommendedActionTypeOrder(), second.recommendedActionTypeOrder());
        assertEquals(first.actions().getFirst().planningDetails(), second.actions().getFirst().planningDetails());
    }

    @Test
    void planStandaloneAction_marksManualOnlyActionAsDeferred() {
        Map<String, Object> details = service.planStandaloneAction(
                ActionType.PREPARE_LISTING_UPDATE,
                ActionPlanRiskLevel.MEDIUM,
                Map.of("executionMode", ActionExecutionMode.MANUAL_ONLY.name())
        );

        assertEquals(1, details.get("sequencingOrder"));
        assertTrue(String.valueOf(details.get("deferHint")).contains("manual-only"));
    }

    private ActionPlanningService.CandidateAction candidate(ActionType actionType, ActionPlanRiskLevel riskLevel) {
        return new ActionPlanningService.CandidateAction(
                ActionPlanIntent.LISTING_OPTIMIZATION,
                actionType,
                ActionTargetType.SHOP,
                1L,
                actionType.name(),
                "Reason",
                Map.of(),
                riskLevel
        );
    }

    private AutopilotPolicyDecision decision(ActionExecutionMode mode, AutopilotPolicySource source) {
        return new AutopilotPolicyDecision(
                switch (mode) {
                    case AUTO_EXECUTABLE -> AutopilotTier.AUTO_EXECUTE;
                    case APPROVAL_REQUIRED -> AutopilotTier.APPROVAL_REQUIRED;
                    case MANUAL_ONLY -> AutopilotTier.MANUAL_ONLY;
                },
                mode,
                AutopilotPolicyDomain.MANUAL_PREPARATION,
                source,
                "test",
                true,
                mode == ActionExecutionMode.AUTO_EXECUTABLE
        );
    }
}
