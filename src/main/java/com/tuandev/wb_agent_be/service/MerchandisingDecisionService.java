package com.tuandev.wb_agent_be.service;

import com.tuandev.wb_agent_be.domain.entity.ActionType;
import com.tuandev.wb_agent_be.domain.entity.AiAnalysisIntent;
import com.tuandev.wb_agent_be.domain.entity.MerchandisingRiskLevel;
import com.tuandev.wb_agent_be.domain.entity.RecommendationPriority;
import com.tuandev.wb_agent_be.domain.entity.StrategyType;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service
public class MerchandisingDecisionService {

    public MerchandisingDecisionProfile strategyProfile(StrategyType strategyType,
                                                        int recommendationPressureCount,
                                                        List<Map<String, Object>> focusProducts,
                                                        Collection<ActionType> actionTypes,
                                                        DecisionLearningService.DecisionLearningProfile learningProfile,
                                                        DecisionMarketIntelligenceService.DecisionMarketProfile marketProfile,
                                                        ResearchAugmentationService.ResearchAugmentationBundle researchBundle) {
        int focusCount = focusProducts == null ? 0 : focusProducts.size();
        boolean competitorPressure = marketProfile != null && marketProfile.competitorSignalStrength() > 0;
        boolean marketTrend = marketProfile != null && marketProfile.marketTrendSignalStrength() > 0;
        boolean learningHistory = learningProfile != null && learningProfile.signalCount() > 0;
        boolean researchContext = researchBundle != null && researchBundle.hasResearch();

        int adjustment = 0;
        List<String> groups = new ArrayList<>();
        if (recommendationPressureCount >= 2 || focusCount >= 2) {
            adjustment += 1;
            groups.add("shop_signals");
        }
        if (competitorPressure) {
            adjustment += 1;
            groups.add("competitor");
        }
        if (marketTrend && marketProfile.priorityAdjustment() > 0) {
            adjustment += 1;
            groups.add("market_trend");
        } else if (marketTrend && marketProfile.priorityAdjustment() < 0) {
            adjustment -= 1;
            groups.add("market_trend");
        }
        if (learningHistory && learningProfile.priorityAdjustment() > 0) {
            adjustment += 1;
            groups.add("learning");
        } else if (learningHistory && learningProfile.priorityAdjustment() < 0) {
            adjustment -= 1;
            groups.add("learning");
        }
        if (researchContext && (competitorPressure || marketTrend || learningHistory)) {
            adjustment += 1;
            groups.add("research");
        }

        adjustment = clamp(adjustment, -2, 2);
        MerchandisingRiskLevel riskLevel = strategyRiskLevel(recommendationPressureCount, competitorPressure, marketTrend, learningHistory, adjustment);
        ActionType nextAction = strategyNextAction(strategyType, competitorPressure, marketTrend, actionTypes);
        String sequencingHint = strategySequencingHint(strategyType, nextAction, competitorPressure, marketTrend);
        String opportunitySummary = strategyOpportunitySummary(strategyType, competitorPressure, marketTrend, learningHistory, focusCount);
        String influenceSummary = influenceSummary(groups, competitorPressure, marketTrend, learningHistory, researchContext);

        return new MerchandisingDecisionProfile(
                adjustment,
                riskLevel,
                opportunitySummary,
                nextAction,
                sequencingHint,
                influenceSummary,
                new LinkedHashSet<>(groups).size(),
                List.copyOf(new LinkedHashSet<>(groups)),
                competitorPressure,
                marketTrend,
                learningHistory,
                researchContext
        );
    }

    public MerchandisingDecisionProfile recommendationProfile(AiAnalysisIntent intent,
                                                              RecommendationPriority basePriority,
                                                              int activeStrategyCount,
                                                              StrategyType dominantStrategyType,
                                                              DecisionLearningService.DecisionLearningProfile learningProfile,
                                                              DecisionMarketIntelligenceService.DecisionMarketProfile marketProfile,
                                                              ResearchAugmentationService.ResearchAugmentationBundle researchBundle) {
        boolean competitorPressure = marketProfile != null && marketProfile.competitorSignalStrength() > 0;
        boolean marketTrend = marketProfile != null && marketProfile.marketTrendSignalStrength() > 0;
        boolean learningHistory = learningProfile != null && learningProfile.signalCount() > 0;
        boolean researchContext = researchBundle != null && researchBundle.hasResearch();

        int adjustment = 0;
        List<String> groups = new ArrayList<>();
        if (activeStrategyCount > 0) {
            groups.add("strategy_signals");
        }
        if (learningHistory && learningProfile.priorityAdjustment() > 0) {
            adjustment += 1;
            groups.add("learning");
        } else if (learningHistory && learningProfile.priorityAdjustment() < 0) {
            adjustment -= 1;
            groups.add("learning");
        }
        if (competitorPressure || marketTrend) {
            adjustment += competitorOrTrendRecommendationBias(intent, dominantStrategyType, competitorPressure, marketTrend, basePriority);
            groups.add(competitorPressure ? "competitor" : "market_trend");
            if (competitorPressure && marketTrend) {
                groups.add("market_trend");
            }
        }
        if (researchContext && (competitorPressure || marketTrend || learningHistory)) {
            groups.add("research");
        }

        adjustment = clamp(adjustment, -1, 1);
        MerchandisingRiskLevel riskLevel = recommendationRiskLevel(dominantStrategyType, competitorPressure, marketTrend, learningHistory, adjustment);
        ActionType nextAction = recommendationNextAction(intent, dominantStrategyType, competitorPressure, marketTrend);
        String sequencingHint = recommendationSequencingHint(intent, nextAction, dominantStrategyType);
        String opportunitySummary = recommendationOpportunitySummary(intent, dominantStrategyType, competitorPressure, marketTrend, learningHistory);
        String influenceSummary = influenceSummary(groups, competitorPressure, marketTrend, learningHistory, researchContext);

        return new MerchandisingDecisionProfile(
                adjustment,
                riskLevel,
                opportunitySummary,
                nextAction,
                sequencingHint,
                influenceSummary,
                new LinkedHashSet<>(groups).size(),
                List.copyOf(new LinkedHashSet<>(groups)),
                competitorPressure,
                marketTrend,
                learningHistory,
                researchContext
        );
    }

    private int competitorOrTrendRecommendationBias(AiAnalysisIntent intent,
                                                    StrategyType dominantStrategyType,
                                                    boolean competitorPressure,
                                                    boolean marketTrend,
                                                    RecommendationPriority basePriority) {
        if (intent == AiAnalysisIntent.AD_CANDIDATES
                && (dominantStrategyType == StrategyType.OPTIMIZATION || dominantStrategyType == StrategyType.RECOVERY)
                && competitorPressure) {
            return -1;
        }
        if (intent == AiAnalysisIntent.SLOW_MOVERS && (competitorPressure || marketTrend)) {
            return 1;
        }
        if (intent == AiAnalysisIntent.SEASONAL_OPPORTUNITIES && marketTrend) {
            return 1;
        }
        if (intent == AiAnalysisIntent.INVENTORY_HEALTH && basePriority != RecommendationPriority.CRITICAL && marketTrend) {
            return 1;
        }
        return 0;
    }

    private MerchandisingRiskLevel strategyRiskLevel(int recommendationPressureCount,
                                                     boolean competitorPressure,
                                                     boolean marketTrend,
                                                     boolean learningHistory,
                                                     int adjustment) {
        if ((competitorPressure && marketTrend) || recommendationPressureCount >= 3 || adjustment >= 2) {
            return MerchandisingRiskLevel.HIGH;
        }
        if (competitorPressure || marketTrend || learningHistory || recommendationPressureCount > 0) {
            return MerchandisingRiskLevel.MEDIUM;
        }
        return MerchandisingRiskLevel.LOW;
    }

    private MerchandisingRiskLevel recommendationRiskLevel(StrategyType dominantStrategyType,
                                                           boolean competitorPressure,
                                                           boolean marketTrend,
                                                           boolean learningHistory,
                                                           int adjustment) {
        if ((dominantStrategyType == StrategyType.RECOVERY && competitorPressure)
                || (competitorPressure && marketTrend)
                || adjustment > 0) {
            return MerchandisingRiskLevel.HIGH;
        }
        if (competitorPressure || marketTrend || learningHistory || dominantStrategyType != null) {
            return MerchandisingRiskLevel.MEDIUM;
        }
        return MerchandisingRiskLevel.LOW;
    }

    private ActionType strategyNextAction(StrategyType strategyType,
                                          boolean competitorPressure,
                                          boolean marketTrend,
                                          Collection<ActionType> actionTypes) {
        if (actionTypes != null && actionTypes.contains(ActionType.PREPARE_LISTING_UPDATE) && (competitorPressure || strategyType == StrategyType.OPTIMIZATION)) {
            return ActionType.PREPARE_LISTING_UPDATE;
        }
        return switch (strategyType) {
            case OPTIMIZATION -> ActionType.PREPARE_LISTING_UPDATE;
            case GROWTH -> competitorPressure ? ActionType.PREPARE_LISTING_UPDATE : ActionType.PREPARE_ADS_STRATEGY;
            case TESTING -> competitorPressure ? ActionType.PREPARE_LISTING_UPDATE : ActionType.PREPARE_ADS_STRATEGY;
            case RECOVERY -> (competitorPressure || marketTrend) ? ActionType.PREPARE_LISTING_UPDATE : ActionType.RUN_AI_ANALYSIS;
            case DEFENSIVE -> ActionType.REFRESH_SYNC;
        };
    }

    private ActionType recommendationNextAction(AiAnalysisIntent intent,
                                                StrategyType dominantStrategyType,
                                                boolean competitorPressure,
                                                boolean marketTrend) {
        return switch (intent) {
            case INVENTORY_HEALTH -> (competitorPressure || dominantStrategyType == StrategyType.RECOVERY)
                    ? ActionType.PREPARE_LISTING_UPDATE : ActionType.REFRESH_SYNC;
            case SLOW_MOVERS -> ActionType.PREPARE_LISTING_UPDATE;
            case AD_CANDIDATES -> (competitorPressure || dominantStrategyType == StrategyType.OPTIMIZATION)
                    ? ActionType.PREPARE_LISTING_UPDATE : ActionType.PREPARE_ADS_STRATEGY;
            case SEASONAL_OPPORTUNITIES -> marketTrend ? ActionType.PREPARE_LISTING_UPDATE : ActionType.RUN_AI_ANALYSIS;
            case SHOP_HEALTH_SUMMARY,
                    TOP_PRIORITIES_TODAY,
                    EXPLAIN_PROBLEM,
                    EXPLAIN_RECOMMENDATION,
                    EXPLAIN_ACTION,
                    WHAT_SHOULD_I_FIX_FIRST -> ActionType.RUN_AI_ANALYSIS;
        };
    }

    private String strategySequencingHint(StrategyType strategyType,
                                          ActionType nextAction,
                                          boolean competitorPressure,
                                          boolean marketTrend) {
        if (nextAction == ActionType.PREPARE_LISTING_UPDATE && competitorPressure) {
            return "Improve listing proof before pushing promotion.";
        }
        return switch (strategyType) {
            case RECOVERY -> "Resolve stock or conversion blockers before broader growth moves.";
            case GROWTH -> marketTrend ? "Tighten merchandising before increasing promotion pressure." : "Validate readiness before scaling promotion.";
            case OPTIMIZATION -> "Improve listing quality before promotion or wider experimentation.";
            case TESTING -> "Use a small listing improvement before broader test spend.";
            case DEFENSIVE -> "Refresh proof and demand signals before committing more effort.";
        };
    }

    private String recommendationSequencingHint(AiAnalysisIntent intent,
                                                ActionType nextAction,
                                                StrategyType dominantStrategyType) {
        if (nextAction == ActionType.PREPARE_LISTING_UPDATE && intent == AiAnalysisIntent.AD_CANDIDATES) {
            return "Improve listing quality before promotion.";
        }
        if (dominantStrategyType == StrategyType.RECOVERY) {
            return "Sequence merchandising fixes before new growth actions.";
        }
        return switch (intent) {
            case INVENTORY_HEALTH -> "Stabilize the listing and stock context before wider demand capture.";
            case SLOW_MOVERS -> "Fix merchandising friction before adding more traffic.";
            case AD_CANDIDATES -> "Confirm merchandising readiness before increasing paid reach.";
            case SEASONAL_OPPORTUNITIES -> "Improve the listing first, then decide whether to scale demand capture.";
            case SHOP_HEALTH_SUMMARY,
                    TOP_PRIORITIES_TODAY,
                    EXPLAIN_PROBLEM,
                    EXPLAIN_RECOMMENDATION,
                    EXPLAIN_ACTION,
                    WHAT_SHOULD_I_FIX_FIRST -> "Review the structured operational context before changing execution order.";
        };
    }

    private String strategyOpportunitySummary(StrategyType strategyType,
                                              boolean competitorPressure,
                                              boolean marketTrend,
                                              boolean learningHistory,
                                              int focusCount) {
        List<String> parts = new ArrayList<>();
        if (focusCount > 0) {
            parts.add("%d product%s need merchandising attention".formatted(focusCount, focusCount == 1 ? "" : "s"));
        }
        if (competitorPressure) {
            parts.add("competitor pressure is visible");
        }
        if (marketTrend) {
            parts.add("market timing is active");
        }
        if (learningHistory) {
            parts.add("past outcomes provide useful direction");
        }
        if (parts.isEmpty()) {
            parts.add("merchandising urgency remains bounded");
        }
        return capitalize(strategyType.name().toLowerCase(Locale.ROOT)) + ": " + String.join(", ", parts) + ".";
    }

    private String recommendationOpportunitySummary(AiAnalysisIntent intent,
                                                    StrategyType dominantStrategyType,
                                                    boolean competitorPressure,
                                                    boolean marketTrend,
                                                    boolean learningHistory) {
        List<String> parts = new ArrayList<>();
        if (dominantStrategyType != null) {
            parts.add("active %s strategy context exists".formatted(dominantStrategyType.name().toLowerCase(Locale.ROOT)));
        }
        if (competitorPressure) {
            parts.add("competitor gaps are pressuring the listing");
        }
        if (marketTrend) {
            parts.add("current trend data supports earlier merchandising attention");
        }
        if (learningHistory) {
            parts.add("past outcomes support the direction");
        }
        if (parts.isEmpty()) {
            parts.add("merchandising signal remains limited");
        }
        return capitalize(intent.name().toLowerCase(Locale.ROOT).replace('_', ' ')) + ": " + String.join(", ", parts) + ".";
    }

    private String influenceSummary(List<String> groups,
                                    boolean competitorPressure,
                                    boolean marketTrend,
                                    boolean learningHistory,
                                    boolean researchContext) {
        if (groups.isEmpty()) {
            return "No strong merchandising influence beyond the base deterministic scoring.";
        }
        List<String> parts = new ArrayList<>();
        if (competitorPressure) {
            parts.add("competitor pressure mattered");
        }
        if (marketTrend) {
            parts.add("market trend mattered");
        }
        if (learningHistory) {
            parts.add("learning history mattered");
        }
        if (researchContext) {
            parts.add("approved research context contributed");
        }
        parts.add("signal groups used: " + String.join(", ", new LinkedHashSet<>(groups)));
        return capitalize(String.join("; ", parts)) + ".";
    }

    private int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private String capitalize(String value) {
        if (value == null || value.isBlank()) {
            return "";
        }
        return Character.toUpperCase(value.charAt(0)) + value.substring(1);
    }

    public record MerchandisingDecisionProfile(
            int priorityAdjustment,
            MerchandisingRiskLevel riskLevel,
            String opportunitySummary,
            ActionType recommendedNextActionType,
            String sequencingHint,
            String influenceSummary,
            int signalCount,
            List<String> signalGroups,
            boolean competitorPressure,
            boolean marketTrendInfluence,
            boolean learningHistoryInfluence,
            boolean researchContextInfluence
    ) {
        public Map<String, Object> toMetadata() {
            Map<String, Object> metadata = new LinkedHashMap<>();
            metadata.put("merchandisingPriorityAdjustment", priorityAdjustment);
            metadata.put("merchandisingRiskLevel", riskLevel.name());
            metadata.put("merchandisingOpportunitySummary", opportunitySummary);
            metadata.put("merchandisingRecommendedNextActionType", recommendedNextActionType == null ? null : recommendedNextActionType.name());
            metadata.put("merchandisingSequencingHint", sequencingHint);
            metadata.put("merchandisingInfluenceSummary", influenceSummary);
            metadata.put("merchandisingSignalCount", signalCount);
            metadata.put("merchandisingSignalGroups", signalGroups);
            metadata.put("merchandisingCompetitorPressure", competitorPressure);
            metadata.put("merchandisingMarketTrendUsed", marketTrendInfluence);
            metadata.put("merchandisingLearningUsed", learningHistoryInfluence);
            metadata.put("merchandisingResearchUsed", researchContextInfluence);
            return metadata;
        }
    }
}
