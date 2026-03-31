package com.tuandev.wb_agent_be.service;

import com.tuandev.wb_agent_be.domain.entity.ActionType;
import com.tuandev.wb_agent_be.domain.entity.AiAnalysisIntent;
import com.tuandev.wb_agent_be.domain.entity.WbLearningSummaryEntity;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class DecisionLearningService {

    private static final int MIN_CONCLUSIVE_OUTCOMES = 3;

    private final LearningSummaryService learningSummaryService;

    public Map<ActionType, WbLearningSummaryEntity> actionTypeSummaryMap(Long shopId) {
        return learningSummaryService.refreshActionTypeSummaryMapForShop(shopId);
    }

    public DecisionLearningProfile strategyProfile(Long shopId, Collection<ActionType> actionTypes) {
        return strategyProfile(actionTypeSummaryMap(shopId), actionTypes);
    }

    public DecisionLearningProfile strategyProfile(Map<ActionType, WbLearningSummaryEntity> summaries,
                                                   Collection<ActionType> actionTypes) {
        LearningComputation computation = compute(summaries, actionTypes);
        int priorityAdjustment = clamp(computation.totalBias(), -8, 8);
        int confidenceAdjustment = confidenceAdjustmentFromBias(priorityAdjustment);
        return new DecisionLearningProfile(
                priorityAdjustment,
                confidenceAdjustment,
                computation.signalCount(),
                computation.summary(),
                computation.usedSignals()
        );
    }

    public DecisionLearningProfile recommendationProfile(Long shopId, AiAnalysisIntent intent) {
        return recommendationProfile(actionTypeSummaryMap(shopId), intent);
    }

    public DecisionLearningProfile recommendationProfile(Map<ActionType, WbLearningSummaryEntity> summaries,
                                                         AiAnalysisIntent intent) {
        LearningComputation computation = compute(summaries, actionTypesForIntent(intent));
        int totalBias = computation.totalBias();
        int priorityAdjustment = recommendationPriorityAdjustment(totalBias);
        int confidenceAdjustment = recommendationConfidenceAdjustment(totalBias);
        return new DecisionLearningProfile(
                priorityAdjustment,
                confidenceAdjustment,
                computation.signalCount(),
                computation.summary(),
                computation.usedSignals()
        );
    }

    private LearningComputation compute(Map<ActionType, WbLearningSummaryEntity> summaries,
                                        Collection<ActionType> actionTypes) {
        List<String> reasons = new ArrayList<>();
        List<String> usedSignals = new ArrayList<>();
        int totalBias = 0;

        for (ActionType actionType : new LinkedHashSet<>(actionTypes)) {
            WbLearningSummaryEntity summary = summaries.get(actionType);
            if (summary == null) {
                continue;
            }
            int conclusive = summary.getSuccessCount() + summary.getNoEffectCount() + summary.getNegativeCount();
            if (conclusive < MIN_CONCLUSIVE_OUTCOMES) {
                continue;
            }

            int bias = bias(summary);
            if (bias == 0) {
                continue;
            }

            totalBias += bias;
            usedSignals.add(actionType.name());
            reasons.add(reasonFor(actionType, summary, conclusive, bias));
        }

        String summary = reasons.isEmpty()
                ? "No strong learning influence from past outcomes."
                : String.join(" ", reasons);
        return new LearningComputation(totalBias, usedSignals.size(), usedSignals, summary);
    }

    private Collection<ActionType> actionTypesForIntent(AiAnalysisIntent intent) {
        if (intent == null) {
            return List.of();
        }
        return switch (intent) {
            case INVENTORY_HEALTH -> List.of(ActionType.ACK_RECOMMENDATION, ActionType.RUN_AI_ANALYSIS, ActionType.REFRESH_SYNC);
            case SLOW_MOVERS -> List.of(ActionType.RUN_AI_ANALYSIS, ActionType.ACK_RECOMMENDATION);
            case AD_CANDIDATES -> List.of(ActionType.PREPARE_ADS_STRATEGY, ActionType.RUN_AI_ANALYSIS);
            case SEASONAL_OPPORTUNITIES -> List.of(ActionType.PREPARE_LISTING_UPDATE, ActionType.RUN_AI_ANALYSIS);
            case SHOP_HEALTH_SUMMARY,
                    TOP_PRIORITIES_TODAY,
                    EXPLAIN_PROBLEM,
                    EXPLAIN_RECOMMENDATION,
                    EXPLAIN_ACTION,
                    WHAT_SHOULD_I_FIX_FIRST -> List.of();
        };
    }

    private int bias(WbLearningSummaryEntity summary) {
        if (summary.getNegativeRate() >= 0.50D) {
            return -4;
        }
        if (summary.getNegativeRate() >= 0.35D) {
            return -2;
        }
        if (summary.getSuccessRate() >= 0.70D && summary.getNegativeRate() <= 0.20D) {
            return 4;
        }
        if (summary.getSuccessRate() >= 0.55D && summary.getNegativeRate() <= 0.20D) {
            return 2;
        }
        return 0;
    }

    private int recommendationPriorityAdjustment(int totalBias) {
        if (totalBias >= 4) {
            return 1;
        }
        if (totalBias <= -4) {
            return -1;
        }
        return 0;
    }

    private int recommendationConfidenceAdjustment(int totalBias) {
        if (totalBias >= 4) {
            return 2;
        }
        if (totalBias >= 2) {
            return 1;
        }
        if (totalBias <= -4) {
            return -2;
        }
        if (totalBias <= -2) {
            return -1;
        }
        return 0;
    }

    private int confidenceAdjustmentFromBias(int priorityAdjustment) {
        if (priorityAdjustment >= 4) {
            return 2;
        }
        if (priorityAdjustment >= 2) {
            return 1;
        }
        if (priorityAdjustment <= -4) {
            return -2;
        }
        if (priorityAdjustment <= -2) {
            return -1;
        }
        return 0;
    }

    private String reasonFor(ActionType actionType,
                             WbLearningSummaryEntity summary,
                             int conclusive,
                             int bias) {
        String direction = bias > 0 ? "historically effective" : "historically weak";
        String rateSummary = "%s success=%.0f%% negative=%.0f%% across %d conclusive outcomes"
                .formatted(
                        actionType.name().toLowerCase(Locale.ROOT),
                        summary.getSuccessRate() * 100D,
                        summary.getNegativeRate() * 100D,
                        conclusive
                );
        String improvementSignal = improvementSignal(summary.getAvgDeltaSummary());
        return improvementSignal == null
                ? "%s; %s.".formatted(rateSummary, direction)
                : "%s; %s; %s.".formatted(rateSummary, direction, improvementSignal);
    }

    private String improvementSignal(Map<String, Object> avgDeltaSummary) {
        if (avgDeltaSummary == null || avgDeltaSummary.isEmpty()) {
            return null;
        }
        Object riskImprovedRate = avgDeltaSummary.get("riskImprovedRate");
        if (riskImprovedRate instanceof Number number && number.doubleValue() >= 0.50D) {
            return "risk improvement appeared in most observed outcomes";
        }
        Object deltaOrderCount = avgDeltaSummary.get("avgDeltaOrderCount");
        if (deltaOrderCount instanceof Number number && number.doubleValue() > 0D) {
            return "average order-count delta remained positive";
        }
        Object deltaUnits = avgDeltaSummary.get("avgDeltaUnits");
        if (deltaUnits instanceof Number number && number.doubleValue() > 0D) {
            return "average unit delta remained positive";
        }
        return null;
    }

    private int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private record LearningComputation(
            int totalBias,
            int signalCount,
            List<String> usedSignals,
            String summary
    ) {
    }

    public record DecisionLearningProfile(
            int priorityAdjustment,
            int confidenceAdjustment,
            int signalCount,
            String influenceSummary,
            List<String> usedSignals
    ) {
        public boolean hasSignal() {
            return signalCount > 0 && (priorityAdjustment != 0 || confidenceAdjustment != 0);
        }
    }
}
