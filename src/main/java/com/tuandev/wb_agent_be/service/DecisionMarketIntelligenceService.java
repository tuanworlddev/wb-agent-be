package com.tuandev.wb_agent_be.service;

import com.tuandev.wb_agent_be.domain.entity.AiAnalysisIntent;
import com.tuandev.wb_agent_be.domain.entity.AnalyticsAggregationLevel;
import com.tuandev.wb_agent_be.domain.entity.CompetitorPricePosition;
import com.tuandev.wb_agent_be.domain.entity.CompetitorStrength;
import com.tuandev.wb_agent_be.domain.entity.SeasonalOpportunityType;
import com.tuandev.wb_agent_be.domain.entity.SeasonalTrendDirection;
import com.tuandev.wb_agent_be.domain.entity.StrategyType;
import com.tuandev.wb_agent_be.domain.entity.WbAnalyticsProductHistoryEntity;
import com.tuandev.wb_agent_be.domain.entity.WbCompetitorInsightEntity;
import com.tuandev.wb_agent_be.domain.entity.WbSeasonalOpportunityEntity;
import com.tuandev.wb_agent_be.domain.repository.WbAnalyticsProductHistoryRepository;
import com.tuandev.wb_agent_be.domain.repository.WbCompetitorInsightRepository;
import com.tuandev.wb_agent_be.domain.repository.WbSeasonalOpportunityRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class DecisionMarketIntelligenceService {

    private final WbCompetitorInsightRepository competitorInsightRepository;
    private final WbSeasonalOpportunityRepository seasonalOpportunityRepository;
    private final WbAnalyticsProductHistoryRepository analyticsProductHistoryRepository;

    @Transactional(readOnly = true)
    public MarketSignalSnapshot snapshot(Long shopId) {
        List<WbCompetitorInsightEntity> competitorInsights = competitorInsightRepository.findAllByShop_ShopId(shopId);
        List<WbSeasonalOpportunityEntity> seasonalOpportunities = seasonalOpportunityRepository.findAllByShop_ShopId(shopId);
        List<WbAnalyticsProductHistoryEntity> historyRows = analyticsProductHistoryRepository.findAllByShop_ShopIdOrderByNmIdAscBucketDateAsc(shopId);
        return buildSnapshot(competitorInsights, seasonalOpportunities, historyRows);
    }

    @Transactional(readOnly = true)
    public DecisionMarketProfile strategyProfile(Long shopId, StrategyType strategyType) {
        return strategyProfile(snapshot(shopId), strategyType);
    }

    public DecisionMarketProfile strategyProfile(MarketSignalSnapshot snapshot, StrategyType strategyType) {
        int adjustment = switch (strategyType) {
            case RECOVERY -> biasForRecovery(snapshot);
            case GROWTH -> biasForGrowth(snapshot);
            case OPTIMIZATION -> biasForOptimization(snapshot);
            case TESTING -> biasForTesting(snapshot);
            case DEFENSIVE -> biasForDefensive(snapshot);
        };
        return toProfile(snapshot, clamp(adjustment, -4, 4));
    }

    @Transactional(readOnly = true)
    public DecisionMarketProfile recommendationProfile(Long shopId, AiAnalysisIntent intent) {
        return recommendationProfile(snapshot(shopId), intent);
    }

    public DecisionMarketProfile recommendationProfile(MarketSignalSnapshot snapshot, AiAnalysisIntent intent) {
        int adjustment = switch (intent) {
            case INVENTORY_HEALTH -> biasForInventoryHealth(snapshot);
            case SLOW_MOVERS -> biasForSlowMovers(snapshot);
            case AD_CANDIDATES -> biasForAdCandidates(snapshot);
            case SEASONAL_OPPORTUNITIES -> biasForSeasonalOpportunities(snapshot);
            case SHOP_HEALTH_SUMMARY,
                    TOP_PRIORITIES_TODAY,
                    EXPLAIN_PROBLEM,
                    EXPLAIN_RECOMMENDATION,
                    EXPLAIN_ACTION,
                    WHAT_SHOULD_I_FIX_FIRST -> 0;
        };
        return toProfile(snapshot, clamp(adjustment, -1, 1));
    }

    MarketSignalSnapshot buildSnapshot(List<WbCompetitorInsightEntity> competitorInsights,
                                       List<WbSeasonalOpportunityEntity> seasonalOpportunities,
                                       List<WbAnalyticsProductHistoryEntity> historyRows) {
        int highCompetitorGapCount = (int) competitorInsights.stream()
                .filter(insight -> safeInt(insight.getScore()) >= 55)
                .count();
        int cheaperCompetitorCount = (int) competitorInsights.stream()
                .filter(insight -> insight.getPricePosition() == CompetitorPricePosition.CHEAPER)
                .count();
        int strongerCompetitorCount = (int) competitorInsights.stream()
                .filter(insight -> insight.getContentStrength() == CompetitorStrength.STRONGER
                        || insight.getImageStrength() == CompetitorStrength.STRONGER
                        || insight.getReviewStrength() == CompetitorStrength.STRONGER)
                .count();
        int premiumVulnerabilityCount = (int) competitorInsights.stream()
                .filter(insight -> insight.getPricePosition() == CompetitorPricePosition.PREMIUM
                        && (insight.getContentStrength() == CompetitorStrength.WEAKER
                        || insight.getReviewStrength() == CompetitorStrength.WEAKER))
                .count();

        int risingSeasonalCount = (int) seasonalOpportunities.stream()
                .filter(this::isRisingOpportunity)
                .count();
        int decliningSeasonalCount = (int) seasonalOpportunities.stream()
                .filter(this::isDecliningOpportunity)
                .count();
        int inSeasonStockRiskCount = (int) seasonalOpportunities.stream()
                .filter(opportunity -> opportunity.getSeasonalType() == SeasonalOpportunityType.IN_SEASON_BUT_STOCK_RISK)
                .count();
        int weakConversionTrendCount = (int) seasonalOpportunities.stream()
                .filter(opportunity -> opportunity.getSeasonalType() == SeasonalOpportunityType.IN_SEASON_BUT_WEAK_CONVERSION)
                .count();
        int preSeasonWarmupCount = (int) seasonalOpportunities.stream()
                .filter(opportunity -> opportunity.getSeasonalType() == SeasonalOpportunityType.PRE_SEASON_WARMUP)
                .count();

        HistoryTrendSignal historyTrendSignal = computeHistoryTrend(historyRows);

        Set<String> competitorSignalLabels = new LinkedHashSet<>();
        if (highCompetitorGapCount > 0) {
            competitorSignalLabels.add("competitor_gap");
        }
        if (cheaperCompetitorCount > 0) {
            competitorSignalLabels.add("cheaper_competitors");
        }
        if (strongerCompetitorCount > 0) {
            competitorSignalLabels.add("stronger_competitors");
        }
        if (premiumVulnerabilityCount > 0) {
            competitorSignalLabels.add("premium_vulnerability");
        }

        Set<String> marketSignalLabels = new LinkedHashSet<>();
        if (risingSeasonalCount > 0) {
            marketSignalLabels.add("rising_seasonal");
        }
        if (decliningSeasonalCount > 0) {
            marketSignalLabels.add("declining_seasonal");
        }
        if (inSeasonStockRiskCount > 0) {
            marketSignalLabels.add("seasonal_stock_risk");
        }
        if (weakConversionTrendCount > 0) {
            marketSignalLabels.add("weak_conversion_trend");
        }
        if (preSeasonWarmupCount > 0) {
            marketSignalLabels.add("pre_season_warmup");
        }
        if (historyTrendSignal.direction() != TrendDirection.FLAT) {
            marketSignalLabels.add("analytics_history_" + historyTrendSignal.direction().name().toLowerCase(Locale.ROOT));
        }

        String competitorSummary = summarizeCompetitorSignals(
                highCompetitorGapCount,
                cheaperCompetitorCount,
                strongerCompetitorCount,
                premiumVulnerabilityCount
        );
        String marketSummary = summarizeMarketSignals(
                risingSeasonalCount,
                decliningSeasonalCount,
                inSeasonStockRiskCount,
                weakConversionTrendCount,
                preSeasonWarmupCount,
                historyTrendSignal
        );

        return new MarketSignalSnapshot(
                highCompetitorGapCount,
                cheaperCompetitorCount,
                strongerCompetitorCount,
                premiumVulnerabilityCount,
                risingSeasonalCount,
                decliningSeasonalCount,
                inSeasonStockRiskCount,
                weakConversionTrendCount,
                preSeasonWarmupCount,
                historyTrendSignal,
                competitorSummary,
                marketSummary,
                List.copyOf(competitorSignalLabels),
                List.copyOf(marketSignalLabels)
        );
    }

    private int biasForRecovery(MarketSignalSnapshot snapshot) {
        int adjustment = 0;
        if (snapshot.inSeasonStockRiskCount() > 0 && snapshot.risingTrendPresent()) {
            adjustment += 3;
        } else if (snapshot.risingTrendPresent()) {
            adjustment += 1;
        }
        if (snapshot.cheaperCompetitorCount() > 0 || snapshot.strongerCompetitorCount() > 0) {
            adjustment += 1;
        }
        return adjustment;
    }

    private int biasForGrowth(MarketSignalSnapshot snapshot) {
        int adjustment = 0;
        if (snapshot.risingTrendPresent()) {
            adjustment += 2;
        }
        if (snapshot.decliningTrendPresent()) {
            adjustment -= 2;
        }
        return adjustment;
    }

    private int biasForOptimization(MarketSignalSnapshot snapshot) {
        int adjustment = 0;
        if (snapshot.highCompetitorGapCount() > 0 || snapshot.strongerCompetitorCount() > 0) {
            adjustment += 2;
        }
        if (snapshot.weakConversionTrendCount() > 0) {
            adjustment += 1;
        }
        return adjustment;
    }

    private int biasForTesting(MarketSignalSnapshot snapshot) {
        int adjustment = 0;
        if (snapshot.preSeasonWarmupCount() > 0 || snapshot.historyTrendSignal().direction() == TrendDirection.RISING) {
            adjustment += 2;
        }
        if (snapshot.decliningTrendPresent()) {
            adjustment -= 1;
        }
        return adjustment;
    }

    private int biasForDefensive(MarketSignalSnapshot snapshot) {
        int adjustment = 0;
        if (snapshot.decliningTrendPresent()) {
            adjustment += 3;
        }
        if (snapshot.premiumVulnerabilityCount() > 0) {
            adjustment += 1;
        }
        return adjustment;
    }

    private int biasForInventoryHealth(MarketSignalSnapshot snapshot) {
        if (snapshot.inSeasonStockRiskCount() > 0 || (snapshot.risingTrendPresent() && snapshot.cheaperCompetitorCount() > 0)) {
            return 1;
        }
        return 0;
    }

    private int biasForSlowMovers(MarketSignalSnapshot snapshot) {
        if (snapshot.decliningTrendPresent() || snapshot.highCompetitorGapCount() > 0 || snapshot.strongerCompetitorCount() > 0) {
            return 1;
        }
        return 0;
    }

    private int biasForAdCandidates(MarketSignalSnapshot snapshot) {
        if (snapshot.decliningTrendPresent()) {
            return -1;
        }
        if (snapshot.risingTrendPresent()) {
            return 1;
        }
        return 0;
    }

    private int biasForSeasonalOpportunities(MarketSignalSnapshot snapshot) {
        if (snapshot.decliningTrendPresent() && !snapshot.risingTrendPresent()) {
            return -1;
        }
        if (snapshot.risingTrendPresent()) {
            return 1;
        }
        return 0;
    }

    private DecisionMarketProfile toProfile(MarketSignalSnapshot snapshot, int priorityAdjustment) {
        return new DecisionMarketProfile(
                priorityAdjustment,
                snapshot.competitorSignalLabels().size(),
                snapshot.marketSignalLabels().size(),
                snapshot.competitorSummary(),
                snapshot.marketSummary(),
                concatSignals(snapshot.competitorSignalLabels(), snapshot.marketSignalLabels())
        );
    }

    private List<String> concatSignals(List<String> competitorSignals, List<String> marketSignals) {
        List<String> signals = new ArrayList<>(competitorSignals.size() + marketSignals.size());
        signals.addAll(competitorSignals);
        signals.addAll(marketSignals);
        return List.copyOf(signals);
    }

    private HistoryTrendSignal computeHistoryTrend(List<WbAnalyticsProductHistoryEntity> historyRows) {
        List<WbAnalyticsProductHistoryEntity> filtered = historyRows.stream()
                .filter(row -> row.getAggregationLevel() == AnalyticsAggregationLevel.DAY)
                .toList();
        List<WbAnalyticsProductHistoryEntity> rows = filtered.isEmpty() ? historyRows : filtered;
        if (rows.size() < 2) {
            return new HistoryTrendSignal(TrendDirection.FLAT, 0, 0, 0, 0);
        }

        Map<java.time.LocalDate, List<WbAnalyticsProductHistoryEntity>> byBucket = rows.stream()
                .filter(row -> row.getBucketDate() != null)
                .collect(Collectors.groupingBy(
                        WbAnalyticsProductHistoryEntity::getBucketDate,
                        java.util.TreeMap::new,
                        Collectors.toList()
                ));
        if (byBucket.size() < 2) {
            return new HistoryTrendSignal(TrendDirection.FLAT, 0, 0, 0, 0);
        }

        List<WbAnalyticsProductHistoryEntity> firstRows = byBucket.values().stream().findFirst().orElse(List.of());
        List<WbAnalyticsProductHistoryEntity> lastRows = byBucket.values().stream().reduce((first, second) -> second).orElse(List.of());
        long firstOpen = sumLong(firstRows, WbAnalyticsProductHistoryEntity::getOpenCount);
        long firstOrder = sumLong(firstRows, WbAnalyticsProductHistoryEntity::getOrderCount);
        long lastOpen = sumLong(lastRows, WbAnalyticsProductHistoryEntity::getOpenCount);
        long lastOrder = sumLong(lastRows, WbAnalyticsProductHistoryEntity::getOrderCount);
        double firstWeighted = firstOpen + (firstOrder * 10.0);
        double lastWeighted = lastOpen + (lastOrder * 10.0);

        TrendDirection direction = TrendDirection.FLAT;
        if (firstWeighted > 0 && lastWeighted >= firstWeighted * 1.15 && (lastOpen - firstOpen >= 10 || lastOrder - firstOrder >= 1)) {
            direction = TrendDirection.RISING;
        } else if (firstWeighted > 0 && lastWeighted <= firstWeighted * 0.85 && (firstOpen - lastOpen >= 10 || firstOrder - lastOrder >= 1)) {
            direction = TrendDirection.FALLING;
        }

        return new HistoryTrendSignal(direction, firstOpen, firstOrder, lastOpen, lastOrder);
    }

    private boolean isRisingOpportunity(WbSeasonalOpportunityEntity opportunity) {
        return opportunity.getTrendDirection() == SeasonalTrendDirection.RISING
                || opportunity.getSeasonalType() == SeasonalOpportunityType.IN_SEASON_PUSH
                || opportunity.getSeasonalType() == SeasonalOpportunityType.PRE_SEASON_WARMUP;
    }

    private boolean isDecliningOpportunity(WbSeasonalOpportunityEntity opportunity) {
        return opportunity.getTrendDirection() == SeasonalTrendDirection.FALLING
                || opportunity.getSeasonalType() == SeasonalOpportunityType.POST_SEASON_DEPRIORITIZE;
    }

    private String summarizeCompetitorSignals(int highCompetitorGapCount,
                                              int cheaperCompetitorCount,
                                              int strongerCompetitorCount,
                                              int premiumVulnerabilityCount) {
        List<String> parts = new ArrayList<>();
        if (highCompetitorGapCount > 0) {
            parts.add("%d competitor gap signals scored 55+".formatted(highCompetitorGapCount));
        }
        if (cheaperCompetitorCount > 0) {
            parts.add("%d competitors are positioned cheaper".formatted(cheaperCompetitorCount));
        }
        if (strongerCompetitorCount > 0) {
            parts.add("%d competitor signals show stronger listing proof".formatted(strongerCompetitorCount));
        }
        if (premiumVulnerabilityCount > 0) {
            parts.add("%d premium-position products lack enough proof".formatted(premiumVulnerabilityCount));
        }
        if (parts.isEmpty()) {
            return "No strong competitor pressure from persisted competitor intelligence.";
        }
        return String.join("; ", parts) + ".";
    }

    private String summarizeMarketSignals(int risingSeasonalCount,
                                          int decliningSeasonalCount,
                                          int inSeasonStockRiskCount,
                                          int weakConversionTrendCount,
                                          int preSeasonWarmupCount,
                                          HistoryTrendSignal historyTrendSignal) {
        List<String> parts = new ArrayList<>();
        if (risingSeasonalCount > 0) {
            parts.add("%d rising seasonal opportunities are active".formatted(risingSeasonalCount));
        }
        if (decliningSeasonalCount > 0) {
            parts.add("%d products show declining seasonal momentum".formatted(decliningSeasonalCount));
        }
        if (inSeasonStockRiskCount > 0) {
            parts.add("%d in-season products are constrained by stock".formatted(inSeasonStockRiskCount));
        }
        if (weakConversionTrendCount > 0) {
            parts.add("%d products show demand with weak conversion".formatted(weakConversionTrendCount));
        }
        if (preSeasonWarmupCount > 0) {
            parts.add("%d products are warming up ahead of season".formatted(preSeasonWarmupCount));
        }
        if (historyTrendSignal.direction() == TrendDirection.RISING) {
            parts.add("shop-level analytics history is rising from opens=%d/orders=%d to opens=%d/orders=%d"
                    .formatted(
                            historyTrendSignal.firstOpenCount(),
                            historyTrendSignal.firstOrderCount(),
                            historyTrendSignal.lastOpenCount(),
                            historyTrendSignal.lastOrderCount()
                    ));
        } else if (historyTrendSignal.direction() == TrendDirection.FALLING) {
            parts.add("shop-level analytics history is cooling from opens=%d/orders=%d to opens=%d/orders=%d"
                    .formatted(
                            historyTrendSignal.firstOpenCount(),
                            historyTrendSignal.firstOrderCount(),
                            historyTrendSignal.lastOpenCount(),
                            historyTrendSignal.lastOrderCount()
                    ));
        }
        if (parts.isEmpty()) {
            return "No strong market trend signal from persisted seasonal and analytics history data.";
        }
        return String.join("; ", parts) + ".";
    }

    private long sumLong(List<WbAnalyticsProductHistoryEntity> rows,
                         java.util.function.Function<WbAnalyticsProductHistoryEntity, Long> extractor) {
        return rows.stream()
                .map(extractor)
                .filter(Objects::nonNull)
                .mapToLong(Long::longValue)
                .sum();
    }

    private int safeInt(Integer value) {
        return value == null ? 0 : value;
    }

    private int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    public enum TrendDirection {
        RISING,
        FALLING,
        FLAT
    }

    public record HistoryTrendSignal(
            TrendDirection direction,
            long firstOpenCount,
            long firstOrderCount,
            long lastOpenCount,
            long lastOrderCount
    ) {
    }

    public record MarketSignalSnapshot(
            int highCompetitorGapCount,
            int cheaperCompetitorCount,
            int strongerCompetitorCount,
            int premiumVulnerabilityCount,
            int risingSeasonalCount,
            int decliningSeasonalCount,
            int inSeasonStockRiskCount,
            int weakConversionTrendCount,
            int preSeasonWarmupCount,
            HistoryTrendSignal historyTrendSignal,
            String competitorSummary,
            String marketSummary,
            List<String> competitorSignalLabels,
            List<String> marketSignalLabels
    ) {
        public boolean risingTrendPresent() {
            return risingSeasonalCount > 0 || preSeasonWarmupCount > 0 || historyTrendSignal.direction() == TrendDirection.RISING;
        }

        public boolean decliningTrendPresent() {
            return decliningSeasonalCount > 0 || historyTrendSignal.direction() == TrendDirection.FALLING;
        }
    }

    public record DecisionMarketProfile(
            int priorityAdjustment,
            int competitorSignalStrength,
            int marketTrendSignalStrength,
            String competitorInfluenceSummary,
            String marketTrendSummary,
            List<String> usedSignals
    ) {
    }
}
