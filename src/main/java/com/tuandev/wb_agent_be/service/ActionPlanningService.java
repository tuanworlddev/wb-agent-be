package com.tuandev.wb_agent_be.service;

import com.tuandev.wb_agent_be.domain.entity.ActionExecutionMode;
import com.tuandev.wb_agent_be.domain.entity.ActionPlanIntent;
import com.tuandev.wb_agent_be.domain.entity.ActionPlanRiskLevel;
import com.tuandev.wb_agent_be.domain.entity.ActionTargetType;
import com.tuandev.wb_agent_be.domain.entity.ActionType;
import com.tuandev.wb_agent_be.domain.entity.StrategyType;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class ActionPlanningService {

    private final AutopilotPolicyService autopilotPolicyService;

    public Map<String, Object> planStandaloneAction(ActionType actionType,
                                                    ActionPlanRiskLevel riskLevel,
                                                    Map<String, Object> policyDetails) {
        ActionExecutionMode executionMode = executionModeFrom(policyDetails);
        List<String> signalGroups = new ArrayList<>();
        int score = baseScore(actionType);
        signalGroups.add("action_type");
        if (riskLevel != null) {
            score += switch (riskLevel) {
                case LOW -> 4;
                case MEDIUM -> 1;
                case HIGH -> -2;
                case CRITICAL -> -4;
            };
            signalGroups.add("risk");
        }
        String prerequisiteHint = executionMode == ActionExecutionMode.APPROVAL_REQUIRED
                ? "Seller approval is required before this action can execute."
                : null;
        String deferHint = null;
        if (executionMode == ActionExecutionMode.AUTO_EXECUTABLE) {
            score += 2;
            signalGroups.add("policy");
        } else if (executionMode == ActionExecutionMode.APPROVAL_REQUIRED) {
            score -= 1;
            signalGroups.add("policy");
        } else if (executionMode == ActionExecutionMode.MANUAL_ONLY) {
            score -= 8;
            deferHint = "Hold this action for manual-only handling under the current policy.";
            signalGroups.add("policy");
        }

        return toPlanningDetails(
                clamp(score, 0, 100),
                1,
                prerequisiteHint,
                deferHint,
                "Standalone action preparation is driven by action type, risk, and current autopilot policy.",
                new LinkedHashSet<>(signalGroups)
        );
    }

    public StrategyPlanningProfile planStrategyActions(StrategyType strategyType,
                                                       int recommendationPressureCount,
                                                       List<CandidateAction> candidates,
                                                       DecisionLearningService.DecisionLearningProfile learningProfile,
                                                       DecisionMarketIntelligenceService.DecisionMarketProfile marketProfile,
                                                       MerchandisingDecisionService.MerchandisingDecisionProfile merchandisingProfile,
                                                       ResearchAugmentationService.ResearchAugmentationBundle researchBundle) {
        if (candidates == null || candidates.isEmpty()) {
            return new StrategyPlanningProfile(List.of(), List.of(), "No action candidates were available for planning.", 0, List.of());
        }

        boolean hasRefresh = contains(candidates, ActionType.REFRESH_SYNC);
        boolean hasListingUpdate = contains(candidates, ActionType.PREPARE_LISTING_UPDATE);
        boolean hasAdsStrategy = contains(candidates, ActionType.PREPARE_ADS_STRATEGY);
        boolean learningPositive = learningProfile != null && learningProfile.priorityAdjustment() > 0;
        boolean marketTrend = marketProfile != null && marketProfile.marketTrendSignalStrength() > 0;
        boolean competitorPressure = marketProfile != null && marketProfile.competitorSignalStrength() > 0;
        boolean researchUsed = researchBundle != null && researchBundle.hasResearch();

        List<PlannedAction> planned = new ArrayList<>();
        for (int index = 0; index < candidates.size(); index++) {
            CandidateAction candidate = candidates.get(index);
            AutopilotPolicyDecision policyDecision = autopilotPolicyService.resolve(candidate.actionType(), candidate.riskLevel());
            int score = baseScore(candidate.actionType());
            List<String> groups = new ArrayList<>();
            groups.add("action_type");
            groups.add("policy");

            if (recommendationPressureCount > 0) {
                groups.add("recommendation_pressure");
            }
            if (recommendationPressureCount >= 2 && candidate.actionType() == ActionType.ACK_RECOMMENDATION) {
                score += 6;
            }
            if (merchandisingProfile != null) {
                if (merchandisingProfile.recommendedNextActionType() == candidate.actionType()) {
                    score += 10;
                    groups.add("merchandising");
                } else if (candidate.actionType() == ActionType.PREPARE_LISTING_UPDATE && merchandisingProfile.competitorPressure()) {
                    score += 6;
                    groups.add("merchandising");
                } else if (candidate.actionType() == ActionType.PREPARE_ADS_STRATEGY && merchandisingProfile.marketTrendInfluence()) {
                    score += 2;
                    groups.add("merchandising");
                }
            }
            if (competitorPressure && candidate.actionType() == ActionType.PREPARE_LISTING_UPDATE) {
                score += 5;
                groups.add("competitor_market");
            }
            if (marketTrend && candidate.actionType() == ActionType.REFRESH_SYNC
                    && (strategyType == StrategyType.RECOVERY || strategyType == StrategyType.DEFENSIVE)) {
                score += 4;
                groups.add("competitor_market");
            }
            if (learningPositive && (candidate.actionType() == ActionType.RUN_AI_ANALYSIS
                    || candidate.actionType() == ActionType.PREPARE_LISTING_UPDATE)) {
                score += 3;
                groups.add("learning");
            }
            if (researchUsed && candidate.actionType() == ActionType.RUN_AI_ANALYSIS) {
                score += 2;
                groups.add("research");
            }

            String prerequisiteHint = null;
            String deferHint = null;
            if (candidate.actionType() == ActionType.RUN_AI_ANALYSIS && hasRefresh
                    && (strategyType == StrategyType.RECOVERY || strategyType == StrategyType.DEFENSIVE)) {
                prerequisiteHint = "Refresh sync before rerunning analysis so the next analysis uses fresh shop data.";
                deferHint = "Delay new analysis until sync refresh completes.";
                score -= 5;
            } else if (candidate.actionType() == ActionType.PREPARE_ADS_STRATEGY && hasListingUpdate) {
                prerequisiteHint = "Prepare listing improvements before promotion changes.";
                deferHint = "Delay ads strategy until the listing proof is stronger.";
                score -= 6;
            } else if (candidate.actionType() == ActionType.ACK_RECOMMENDATION && recommendationPressureCount >= 2) {
                prerequisiteHint = "Acknowledge the highest-pressure recommendations before broader follow-up actions.";
            }

            score += switch (policyDecision.executionMode()) {
                case AUTO_EXECUTABLE -> 2;
                case APPROVAL_REQUIRED -> -1;
                case MANUAL_ONLY -> -8;
            };
            if (policyDecision.executionMode() == ActionExecutionMode.MANUAL_ONLY && deferHint == null) {
                deferHint = "Hold this action for manual-only handling under the current policy.";
            }

            planned.add(new PlannedAction(
                    candidate,
                    score,
                    index,
                    prerequisiteHint,
                    deferHint,
                    List.copyOf(new LinkedHashSet<>(groups))
            ));
        }

        Comparator<PlannedAction> comparator = Comparator
                .comparingInt(PlannedAction::score).reversed()
                .thenComparingInt(action -> action.deferHint() == null ? 0 : 1)
                .thenComparingInt(PlannedAction::originalOrder)
                .thenComparing(action -> action.candidate().actionType().name());
        List<PlannedAction> ordered = planned.stream().sorted(comparator).toList();

        List<PlannedActionResult> results = new ArrayList<>();
        List<String> recommendedOrder = new ArrayList<>();
        LinkedHashSet<String> overallGroups = new LinkedHashSet<>();
        for (int i = 0; i < ordered.size(); i++) {
            PlannedAction action = ordered.get(i);
            overallGroups.addAll(action.signalGroups());
            recommendedOrder.add(action.candidate().actionType().name());
            results.add(new PlannedActionResult(
                    action.candidate(),
                    toPlanningDetails(
                            clamp(action.score(), 0, 100),
                            i + 1,
                            action.prerequisiteHint(),
                            action.deferHint(),
                            influenceSummary(action),
                            new LinkedHashSet<>(action.signalGroups())
                    )
            ));
        }

        String summary = overallSummary(results, hasRefresh, hasListingUpdate, hasAdsStrategy, strategyType);
        return new StrategyPlanningProfile(
                List.copyOf(results),
                List.copyOf(recommendedOrder),
                summary,
                overallGroups.size(),
                List.copyOf(overallGroups)
        );
    }

    public record CandidateAction(
            ActionPlanIntent intent,
            ActionType actionType,
            ActionTargetType targetType,
            Long targetId,
            String title,
            String reasonSummary,
            Map<String, Object> payload,
            ActionPlanRiskLevel riskLevel
    ) {
    }

    public record PlannedActionResult(
            CandidateAction candidate,
            Map<String, Object> planningDetails
    ) {
    }

    public record StrategyPlanningProfile(
            List<PlannedActionResult> actions,
            List<String> recommendedActionTypeOrder,
            String influenceSummary,
            int signalCount,
            List<String> signalGroups
    ) {
    }

    private ActionExecutionMode executionModeFrom(Map<String, Object> policyDetails) {
        Object mode = policyDetails == null ? null : policyDetails.get("executionMode");
        if (mode instanceof String value) {
            try {
                return ActionExecutionMode.valueOf(value);
            } catch (IllegalArgumentException ignored) {
                return ActionExecutionMode.APPROVAL_REQUIRED;
            }
        }
        return ActionExecutionMode.APPROVAL_REQUIRED;
    }

    private boolean contains(Collection<CandidateAction> actions, ActionType actionType) {
        return actions.stream().anyMatch(action -> action.actionType() == actionType);
    }

    private int baseScore(ActionType actionType) {
        return switch (actionType) {
            case PREPARE_LISTING_UPDATE -> 66;
            case REFRESH_SYNC -> 64;
            case RUN_AI_ANALYSIS -> 58;
            case ACK_RECOMMENDATION -> 54;
            case PREPARE_ADS_STRATEGY -> 48;
            case PREPARE_REPLY_DRAFT -> 44;
            case CREATE_SELLER_TAG, ASSIGN_SELLER_TAG_TO_CARD, UPDATE_CARD_DESCRIPTION, UPDATE_SELLER_TAG, DELETE_SELLER_TAG -> 40;
        };
    }

    private Map<String, Object> toPlanningDetails(int score,
                                                  int sequencingOrder,
                                                  String prerequisiteHint,
                                                  String deferHint,
                                                  String influenceSummary,
                                                  LinkedHashSet<String> signalGroups) {
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("preparationPriorityScore", score);
        details.put("sequencingOrder", sequencingOrder);
        details.put("prerequisiteHint", prerequisiteHint);
        details.put("deferHint", deferHint);
        details.put("planningInfluenceSummary", influenceSummary);
        details.put("planningSignalCount", signalGroups.size());
        details.put("planningSignalGroups", List.copyOf(signalGroups));
        return details;
    }

    private String influenceSummary(PlannedAction action) {
        String type = action.candidate().actionType().name().toLowerCase(Locale.ROOT);
        if (action.deferHint() != null) {
            return "%s is deferred because %s".formatted(type, action.deferHint().toLowerCase(Locale.ROOT));
        }
        if (action.prerequisiteHint() != null) {
            return "%s is sequenced with a prerequisite because %s".formatted(type, action.prerequisiteHint().toLowerCase(Locale.ROOT));
        }
        return "%s is ranked by action value, current policy, and active strategy signals.".formatted(type);
    }

    private String overallSummary(List<PlannedActionResult> results,
                                  boolean hasRefresh,
                                  boolean hasListingUpdate,
                                  boolean hasAdsStrategy,
                                  StrategyType strategyType) {
        if (results.isEmpty()) {
            return "No action planning sequence was generated.";
        }
        String first = results.getFirst().candidate().actionType().name();
        if (hasRefresh && results.stream().anyMatch(item -> item.candidate().actionType() == ActionType.RUN_AI_ANALYSIS)
                && (strategyType == StrategyType.RECOVERY || strategyType == StrategyType.DEFENSIVE)) {
            return "Refresh data before running deeper analysis, then continue with the remaining actions in descending planning priority.";
        }
        if (hasListingUpdate && hasAdsStrategy) {
            return "Improve listing quality before promotion-oriented actions, then follow the remaining actions in descending planning priority.";
        }
        return "%s currently leads the preparation order based on bounded planning signals.".formatted(first);
    }

    private int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private record PlannedAction(
            CandidateAction candidate,
            int score,
            int originalOrder,
            String prerequisiteHint,
            String deferHint,
            List<String> signalGroups
    ) {
    }
}
