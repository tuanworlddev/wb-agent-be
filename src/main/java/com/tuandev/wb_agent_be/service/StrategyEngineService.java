package com.tuandev.wb_agent_be.service;

import com.tuandev.wb_agent_be.domain.dto.action.ActionPlanResponse;
import com.tuandev.wb_agent_be.domain.dto.ads.AdsIntelligenceResponse;
import com.tuandev.wb_agent_be.domain.dto.ads.AdsIntelligenceSort;
import com.tuandev.wb_agent_be.domain.dto.competitor.CompetitorInsightResponse;
import com.tuandev.wb_agent_be.domain.dto.competitor.CompetitorInsightSort;
import com.tuandev.wb_agent_be.domain.dto.inventory.InventoryRiskResponse;
import com.tuandev.wb_agent_be.domain.dto.inventory.InventoryRiskSort;
import com.tuandev.wb_agent_be.domain.dto.seasonal.SeasonalOpportunityResponse;
import com.tuandev.wb_agent_be.domain.dto.seasonal.SeasonalOpportunitySort;
import com.tuandev.wb_agent_be.domain.dto.seo.SeoOpportunityResponse;
import com.tuandev.wb_agent_be.domain.dto.seo.SeoOpportunitySort;
import com.tuandev.wb_agent_be.domain.dto.strategy.StrategyListResponse;
import com.tuandev.wb_agent_be.domain.dto.strategy.StrategyResponse;
import com.tuandev.wb_agent_be.domain.entity.ActionPlanIntent;
import com.tuandev.wb_agent_be.domain.entity.ActionPlanRiskLevel;
import com.tuandev.wb_agent_be.domain.entity.ActionPlanSourceType;
import com.tuandev.wb_agent_be.domain.entity.ActionTargetType;
import com.tuandev.wb_agent_be.domain.entity.ActionType;
import com.tuandev.wb_agent_be.domain.entity.AdsCandidateType;
import com.tuandev.wb_agent_be.domain.entity.AdsReadinessLevel;
import com.tuandev.wb_agent_be.domain.entity.AiAnalysisIntent;
import com.tuandev.wb_agent_be.domain.entity.CompetitorPricePosition;
import com.tuandev.wb_agent_be.domain.entity.CompetitorStrength;
import com.tuandev.wb_agent_be.domain.entity.InventoryRiskLevel;
import com.tuandev.wb_agent_be.domain.entity.InventoryRiskType;
import com.tuandev.wb_agent_be.domain.entity.RecommendationPriority;
import com.tuandev.wb_agent_be.domain.entity.RecommendationStatus;
import com.tuandev.wb_agent_be.domain.entity.SeasonalOpportunityType;
import com.tuandev.wb_agent_be.domain.entity.SeasonalTrendDirection;
import com.tuandev.wb_agent_be.domain.entity.SeoOpportunityType;
import com.tuandev.wb_agent_be.domain.entity.StrategyStatus;
import com.tuandev.wb_agent_be.domain.entity.StrategyTimeHorizon;
import com.tuandev.wb_agent_be.domain.entity.StrategyType;
import com.tuandev.wb_agent_be.domain.entity.WbActionPlanEntity;
import com.tuandev.wb_agent_be.domain.entity.WbAnalyticsProductSnapshotEntity;
import com.tuandev.wb_agent_be.domain.entity.WbRecommendationEntity;
import com.tuandev.wb_agent_be.domain.entity.WbShopEntity;
import com.tuandev.wb_agent_be.domain.entity.WbLearningSummaryEntity;
import com.tuandev.wb_agent_be.domain.entity.WbStrategyActionPlanEntity;
import com.tuandev.wb_agent_be.domain.entity.WbStrategyEntity;
import com.tuandev.wb_agent_be.domain.repository.WbAdsIntelligenceRepository;
import com.tuandev.wb_agent_be.domain.repository.WbAnalyticsProductSnapshotRepository;
import com.tuandev.wb_agent_be.domain.repository.WbCompetitorInsightRepository;
import com.tuandev.wb_agent_be.domain.repository.WbRecommendationRepository;
import com.tuandev.wb_agent_be.domain.repository.WbSeasonalOpportunityRepository;
import com.tuandev.wb_agent_be.domain.repository.WbSeoOpportunityRepository;
import com.tuandev.wb_agent_be.domain.repository.WbStrategyActionPlanRepository;
import com.tuandev.wb_agent_be.domain.repository.WbStrategyRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class StrategyEngineService {

    private static final int DEFAULT_LIMIT = 25;
    private static final int FOCUS_LIMIT = 3;

    private final ShopService shopService;
    private final InventoryRiskService inventoryRiskService;
    private final WbRecommendationRepository recommendationRepository;
    private final WbSeoOpportunityRepository seoOpportunityRepository;
    private final AdsIntelligenceService adsIntelligenceService;
    private final WbAdsIntelligenceRepository adsIntelligenceRepository;
    private final SeasonalScoringService seasonalScoringService;
    private final WbSeasonalOpportunityRepository seasonalOpportunityRepository;
    private final WbCompetitorInsightRepository competitorInsightRepository;
    private final WbAnalyticsProductSnapshotRepository analyticsProductSnapshotRepository;
    private final DecisionLearningService decisionLearningService;
    private final DecisionMarketIntelligenceService decisionMarketIntelligenceService;
    private final ResearchAugmentationService researchAugmentationService;
    private final MerchandisingDecisionService merchandisingDecisionService;
    private final ActionPlanningService actionPlanningService;
    private final ActionPlanService actionPlanService;
    private final WbStrategyRepository strategyRepository;
    private final WbStrategyActionPlanRepository strategyActionPlanRepository;

    @Transactional(readOnly = true)
    public StrategyListResponse listStrategies(Long userId, Long shopId) {
        return listStrategies(userId, shopId, null, StrategyStatus.ACTIVE, null);
    }

    @Transactional(readOnly = true)
    public StrategyListResponse listStrategies(Long userId,
                                               Long shopId,
                                               StrategyType strategyType,
                                               StrategyStatus status,
                                               StrategyTimeHorizon timeHorizon) {
        shopService.getOwnedShopOrThrow(userId, shopId);
        List<WbStrategyEntity> source = strategyType == null && timeHorizon == null && status != null
                ? strategyRepository.findAllByShop_ShopIdAndStatusOrderByPriorityScoreDescCreatedAtDesc(shopId, status)
                : strategyRepository.findAllByShop_ShopId(shopId);
        List<WbStrategyEntity> filtered = source.stream()
                .filter(strategy -> strategyType == null || strategy.getStrategyType() == strategyType)
                .filter(strategy -> status == null || strategy.getStatus() == status)
                .filter(strategy -> timeHorizon == null || strategy.getTimeHorizon() == timeHorizon)
                .sorted(Comparator.comparing(WbStrategyEntity::getPriorityScore).reversed()
                        .thenComparing(WbStrategyEntity::getCreatedAt, Comparator.reverseOrder()))
                .toList();
        return new StrategyListResponse(mapResponses(filtered));
    }

    @Transactional(readOnly = true)
    public StrategyResponse getStrategy(Long userId, Long shopId, Long strategyId) {
        shopService.getOwnedShopOrThrow(userId, shopId);
        WbStrategyEntity strategy = strategyRepository.findByIdAndShop_ShopId(strategyId, shopId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Strategy not found"));
        return mapResponses(List.of(strategy)).getFirst();
    }

    @Transactional
    public StrategyListResponse generateStrategies(Long userId, Long shopId) {
        WbShopEntity shop = shopService.getOwnedShopOrThrow(userId, shopId);
        return generateStrategiesForShop(shop);
    }

    @Transactional
    public StrategyListResponse generateStrategiesForShop(Long shopId) {
        WbShopEntity shop = shopService.getShopOrThrow(shopId);
        return generateStrategiesForShop(shop);
    }

    private StrategyListResponse generateStrategiesForShop(WbShopEntity shop) {
        Signals signals = loadSignals(shop);
        Map<ActionType, WbLearningSummaryEntity> actionTypeLearning =
                decisionLearningService.actionTypeSummaryMap(shop.getShopId());
        DecisionMarketIntelligenceService.MarketSignalSnapshot marketSnapshot =
                decisionMarketIntelligenceService.snapshot(shop.getShopId());

        archiveActiveStrategies(shop.getShopId());

        List<GeneratedStrategy> generated = new ArrayList<>();
        maybeAdd(generated, buildRecoveryStrategy(shop, signals));
        maybeAdd(generated, buildGrowthStrategy(shop, signals));
        maybeAdd(generated, buildOptimizationStrategy(shop, signals));
        maybeAdd(generated, buildTestingStrategy(shop, signals));
        maybeAdd(generated, buildDefensiveStrategy(shop, signals));

        generated = generated.stream()
                .map(strategy -> enrichStrategy(actionTypeLearning, marketSnapshot, strategy))
                .collect(Collectors.toCollection(ArrayList::new));

        generated.sort(Comparator.comparing(GeneratedStrategy::priorityScore).reversed()
                .thenComparing(GeneratedStrategy::strategyType));

        OffsetDateTime now = OffsetDateTime.now();
        List<WbStrategyEntity> savedStrategies = new ArrayList<>();
        for (GeneratedStrategy generatedStrategy : generated) {
            WbStrategyEntity entity = new WbStrategyEntity();
            entity.setShop(shop);
            entity.setStrategyType(generatedStrategy.strategyType());
            entity.setTitle(generatedStrategy.title());
            entity.setSummary(generatedStrategy.summary());
            entity.setPriorityScore(clamp(generatedStrategy.priorityScore()));
            entity.setRiskLevel(generatedStrategy.riskLevel());
            entity.setTimeHorizon(generatedStrategy.timeHorizon());
            entity.setFocusProducts(generatedStrategy.focusProducts());
            entity.setSupportingSignals(generatedStrategy.supportingSignals());
            entity.setStatus(StrategyStatus.ACTIVE);
            entity.setCreatedAt(now);
            entity.setUpdatedAt(now);
            entity = strategyRepository.save(entity);

            int position = 0;
            for (ActionSpec actionSpec : generatedStrategy.actions()) {
                WbActionPlanEntity actionPlan = actionPlanService.createGeneratedActionPlan(
                        shop,
                        ActionPlanSourceType.SYSTEM,
                        actionSpec.intent(),
                        actionSpec.actionType(),
                        actionSpec.targetType(),
                        actionSpec.targetId(),
                        actionSpec.title(),
                        actionSpec.reasonSummary(),
                        actionSpec.payload(),
                        actionSpec.riskLevel(),
                        actionSpec.planningDetails(),
                        entity,
                        position + 1
                );

                WbStrategyActionPlanEntity link = new WbStrategyActionPlanEntity();
                link.setStrategy(entity);
                link.setActionPlan(actionPlan);
                link.setPosition(position++);
                link.setCreatedAt(now);
                strategyActionPlanRepository.save(link);
            }

            savedStrategies.add(entity);
        }

        savedStrategies.sort(Comparator.comparing(WbStrategyEntity::getPriorityScore).reversed()
                .thenComparing(WbStrategyEntity::getCreatedAt, Comparator.reverseOrder()));
        return new StrategyListResponse(mapResponses(savedStrategies));
    }

    private void archiveActiveStrategies(Long shopId) {
        OffsetDateTime now = OffsetDateTime.now();
        List<WbStrategyEntity> active = strategyRepository.findAllByShop_ShopIdAndStatus(shopId, StrategyStatus.ACTIVE);
        if (active.isEmpty()) {
            return;
        }
        active.forEach(strategy -> {
            strategy.setStatus(StrategyStatus.ARCHIVED);
            strategy.setUpdatedAt(now);
        });
        strategyRepository.saveAll(active);
    }

    private Signals loadSignals(WbShopEntity shop) {
        Long shopId = shop.getShopId();
        List<InventoryRiskResponse> inventoryRisks = inventoryRiskService.listRisksForShop(
                shop,
                null,
                true,
                InventoryRiskSort.SCORE_DESC,
                0,
                DEFAULT_LIMIT
        ).items();

        List<WbRecommendationRepository.RecommendationHighlightProjection> recommendationHighlights =
                recommendationRepository.findTopHighlightsByShopIdAndStatus(
                        shopId,
                        RecommendationStatus.OPEN,
                        PageRequest.of(0, DEFAULT_LIMIT)
                );

        List<SeoOpportunityResponse> seoOpportunities = seoOpportunityRepository.findFilteredByShopId(
                shopId,
                null,
                null,
                true,
                PageRequest.of(0, DEFAULT_LIMIT, Sort.by(Sort.Order.desc("score"), Sort.Order.desc("updatedAt")))
        ).getContent().stream().map(opportunity -> new SeoOpportunityResponse(
                opportunity.getId(),
                opportunity.getCard().getId(),
                opportunity.getNmId(),
                opportunity.getProductTitle(),
                Boolean.TRUE.equals(opportunity.getCardActive()),
                opportunity.getOpportunityType(),
                opportunity.getScore(),
                opportunity.getReasonSummary(),
                opportunity.getSuggestedOptimizationFocus(),
                opportunity.getSignals(),
                opportunity.getCreatedAt().toString(),
                opportunity.getUpdatedAt().toString()
        )).toList();

        List<AdsIntelligenceResponse> adsIntelligence = adsIntelligenceService.listIntelligence(
                shop.getUser().getUserId(),
                shopId,
                null,
                null,
                true,
                AdsIntelligenceSort.SCORE_DESC,
                0,
                DEFAULT_LIMIT
        ).items();

        List<SeasonalOpportunityResponse> seasonalOpportunities = seasonalScoringService.listOpportunities(
                shop.getUser().getUserId(),
                shopId,
                null,
                null,
                null,
                true,
                SeasonalOpportunitySort.SCORE_DESC,
                0,
                DEFAULT_LIMIT
        ).items();

        List<CompetitorInsightResponse> competitorInsights = competitorInsightRepository.findFilteredByShopId(
                shopId,
                null,
                null,
                null,
                PageRequest.of(0, DEFAULT_LIMIT, Sort.by(Sort.Order.desc("score"), Sort.Order.desc("updatedAt")))
        ).getContent().stream().map(insight -> new CompetitorInsightResponse(
                insight.getId(),
                insight.getCard().getId(),
                insight.getNmId(),
                insight.getProductTitle(),
                insight.getScore(),
                insight.getPricePosition(),
                insight.getContentStrength(),
                insight.getImageStrength(),
                insight.getReviewStrength(),
                insight.getGapSummary(),
                insight.getSuggestedImprovements(),
                insight.getSupportingSignals(),
                insight.getCreatedAt().toString(),
                insight.getUpdatedAt().toString()
        )).toList();

        WbAnalyticsProductSnapshotEntity latestSnapshot = analyticsProductSnapshotRepository
                .findTopByShop_ShopIdOrderBySelectedEndDateDescIdDesc(shopId)
                .orElse(null);

        return new Signals(
                inventoryRisks,
                recommendationHighlights,
                seoOpportunities,
                adsIntelligence,
                seasonalOpportunities,
                competitorInsights,
                latestSnapshot
        );
    }

    private GeneratedStrategy buildRecoveryStrategy(WbShopEntity shop, Signals signals) {
        List<InventoryRiskResponse> criticalInventory = signals.inventoryRisks().stream()
                .filter(risk -> risk.riskLevel() == InventoryRiskLevel.CRITICAL || risk.riskType() == InventoryRiskType.OUT_OF_STOCK)
                .limit(FOCUS_LIMIT)
                .toList();
        List<AdsIntelligenceResponse> blockedAds = signals.adsIntelligence().stream()
                .filter(item -> item.candidateType() == AdsCandidateType.DO_NOT_PROMOTE_LOW_STOCK
                        || item.candidateType() == AdsCandidateType.DO_NOT_PROMOTE_WEAK_CONVERSION)
                .limit(FOCUS_LIMIT)
                .toList();
        long criticalRecommendations = signals.recommendationHighlights().stream()
                .filter(item -> item.getPriority() == RecommendationPriority.CRITICAL)
                .count();

        if (criticalInventory.isEmpty() && blockedAds.isEmpty() && criticalRecommendations == 0) {
            return null;
        }

        List<Map<String, Object>> focusProducts = mergeFocusProducts(
                criticalInventory.stream().map(item -> focusProduct(item.cardId(), item.nmId(), item.productTitle(), "inventory_risk", item.score())).toList(),
                blockedAds.stream().map(item -> focusProduct(item.cardId(), item.nmId(), item.productTitle(), "ads_blocker", item.score())).toList()
        );

        int topInventoryScore = criticalInventory.stream().mapToInt(InventoryRiskResponse::score).max().orElse(0);
        int topBlockedAdsScore = blockedAds.stream().mapToInt(AdsIntelligenceResponse::score).max().orElse(0);
        int priority = clamp(Math.max(topInventoryScore, topBlockedAdsScore) + (int) Math.min(criticalRecommendations * 5, 15));

        Map<String, Object> supportingSignals = baseSupportingSignals(signals);
        supportingSignals.put("criticalInventoryCount", criticalInventory.size());
        supportingSignals.put("blockedAdsCount", blockedAds.size());
        supportingSignals.put("criticalRecommendationCount", criticalRecommendations);

        List<ActionSpec> actions = new ArrayList<>();
        actions.add(new ActionSpec(
                ActionPlanIntent.SYNC_OPERATIONS,
                ActionType.REFRESH_SYNC,
                ActionTargetType.SHOP,
                shop.getShopId(),
                "Refresh inventory and dashboard signals",
                "Refresh stock and dashboard data before making recovery moves on at-risk products.",
                Map.of("scope", "inventory"),
                ActionPlanRiskLevel.LOW,
                Map.of()
        ));
        actions.add(new ActionSpec(
                ActionPlanIntent.AI_ANALYSIS,
                ActionType.RUN_AI_ANALYSIS,
                ActionTargetType.SHOP,
                shop.getShopId(),
                "Run inventory recovery analysis",
                "Re-evaluate inventory health for the products that are currently blocking growth.",
                aiPayload(AiAnalysisIntent.INVENTORY_HEALTH, focusProducts),
                ActionPlanRiskLevel.MEDIUM,
                Map.of()
        ));

        AdsIntelligenceResponse weakConversion = blockedAds.stream()
                .filter(item -> item.candidateType() == AdsCandidateType.DO_NOT_PROMOTE_WEAK_CONVERSION)
                .findFirst()
                .orElse(null);
        if (weakConversion != null) {
            actions.add(new ActionSpec(
                    ActionPlanIntent.LISTING_OPTIMIZATION,
                    ActionType.PREPARE_LISTING_UPDATE,
                    ActionTargetType.CARD,
                    weakConversion.cardId(),
                    "Prepare recovery listing fixes",
                    "Prepare conversion-focused listing fixes before trying to recover paid demand.",
                    Map.of("cardId", weakConversion.cardId(), "nmId", weakConversion.nmId(), "mode", "recovery"),
                    ActionPlanRiskLevel.MEDIUM,
                    Map.of()
            ));
        }

        return new GeneratedStrategy(
                StrategyType.RECOVERY,
                "Recover blocked demand before pushing growth",
                "Focus first on stockouts and weak-conversion blockers that are preventing current demand from turning into revenue.",
                Math.max(priority, 72),
                ActionPlanRiskLevel.HIGH,
                StrategyTimeHorizon.SHORT,
                focusProducts,
                supportingSignals,
                actions
        );
    }

    private GeneratedStrategy buildGrowthStrategy(WbShopEntity shop, Signals signals) {
        List<AdsIntelligenceResponse> readyAds = signals.adsIntelligence().stream()
                .filter(item -> item.candidateType() == AdsCandidateType.READY_TO_PROMOTE
                        && item.readinessLevel() == AdsReadinessLevel.HIGH)
                .limit(FOCUS_LIMIT)
                .toList();
        List<SeasonalOpportunityResponse> inSeasonPush = signals.seasonalOpportunities().stream()
                .filter(item -> item.seasonalType() == SeasonalOpportunityType.IN_SEASON_PUSH)
                .limit(FOCUS_LIMIT)
                .toList();

        if (readyAds.isEmpty() && inSeasonPush.isEmpty()) {
            return null;
        }

        List<Map<String, Object>> focusProducts = mergeFocusProducts(
                readyAds.stream().map(item -> focusProduct(item.cardId(), item.nmId(), item.productTitle(), "ads_ready", item.score())).toList(),
                inSeasonPush.stream().map(item -> focusProduct(item.cardId(), item.nmId(), item.productTitle(), "in_season_push", item.score())).toList()
        );
        int priority = clamp(Math.max(
                readyAds.stream().mapToInt(AdsIntelligenceResponse::score).max().orElse(0),
                inSeasonPush.stream().mapToInt(SeasonalOpportunityResponse::score).max().orElse(0)
        ) + 5);

        Map<String, Object> supportingSignals = baseSupportingSignals(signals);
        supportingSignals.put("readyAdsCount", readyAds.size());
        supportingSignals.put("inSeasonPushCount", inSeasonPush.size());

        Long targetCardId = (Long) focusProducts.getFirst().get("card_id");
        Long targetNmId = (Long) focusProducts.getFirst().get("nm_id");

        List<ActionSpec> actions = List.of(
                new ActionSpec(
                        ActionPlanIntent.ADS_STRATEGY,
                        ActionType.PREPARE_ADS_STRATEGY,
                        ActionTargetType.CARD,
                        targetCardId,
                        "Prepare growth campaign plan",
                        "Prepare a seller-reviewed ads strategy for the highest-confidence growth product.",
                        Map.of("cardId", targetCardId, "nmId", targetNmId, "mode", "scale"),
                        ActionPlanRiskLevel.MEDIUM,
                        Map.of()
                ),
                new ActionSpec(
                        ActionPlanIntent.AI_ANALYSIS,
                        ActionType.RUN_AI_ANALYSIS,
                        ActionTargetType.SHOP,
                        shop.getShopId(),
                        "Run growth prioritization analysis",
                        "Run a fresh ad-candidate analysis over the products most ready to scale now.",
                        aiPayload(AiAnalysisIntent.AD_CANDIDATES, focusProducts),
                        ActionPlanRiskLevel.MEDIUM,
                        Map.of()
                )
        );

        return new GeneratedStrategy(
                StrategyType.GROWTH,
                "Scale products that are already ready to win",
                "Push the products with healthy stock, proven demand, and strong promotion readiness before spreading budget wider.",
                Math.max(priority, 75),
                ActionPlanRiskLevel.MEDIUM,
                StrategyTimeHorizon.SHORT,
                focusProducts,
                supportingSignals,
                actions
        );
    }

    private GeneratedStrategy buildOptimizationStrategy(WbShopEntity shop, Signals signals) {
        List<SeoOpportunityResponse> seoGaps = signals.seoOpportunities().stream()
                .filter(item -> item.score() >= 55)
                .limit(FOCUS_LIMIT)
                .toList();
        List<CompetitorInsightResponse> competitorGaps = signals.competitorInsights().stream()
                .filter(item -> item.score() >= 45)
                .limit(FOCUS_LIMIT)
                .toList();
        List<SeasonalOpportunityResponse> weakConversion = signals.seasonalOpportunities().stream()
                .filter(item -> item.seasonalType() == SeasonalOpportunityType.IN_SEASON_BUT_WEAK_CONVERSION)
                .limit(FOCUS_LIMIT)
                .toList();

        if (seoGaps.isEmpty() && competitorGaps.isEmpty() && weakConversion.isEmpty()) {
            return null;
        }

        List<Map<String, Object>> focusProducts = mergeFocusProducts(
                seoGaps.stream().map(item -> focusProduct(item.cardId(), item.nmId(), item.productTitle(), "seo_gap", item.score())).toList(),
                competitorGaps.stream().map(item -> focusProduct(item.cardId(), item.nmId(), item.productTitle(), "competitor_gap", item.score())).toList(),
                weakConversion.stream().map(item -> focusProduct(item.cardId(), item.nmId(), item.productTitle(), "weak_conversion", item.score())).toList()
        );
        int priority = clamp(Math.max(
                seoGaps.stream().mapToInt(SeoOpportunityResponse::score).max().orElse(0),
                Math.max(
                        competitorGaps.stream().mapToInt(CompetitorInsightResponse::score).max().orElse(0),
                        weakConversion.stream().mapToInt(SeasonalOpportunityResponse::score).max().orElse(0)
                )
        ));

        Map<String, Object> supportingSignals = baseSupportingSignals(signals);
        supportingSignals.put("seoGapCount", seoGaps.size());
        supportingSignals.put("competitorGapCount", competitorGaps.size());
        supportingSignals.put("weakConversionSeasonalCount", weakConversion.size());

        Long targetCardId = (Long) focusProducts.getFirst().get("card_id");
        Long targetNmId = (Long) focusProducts.getFirst().get("nm_id");

        List<ActionSpec> actions = List.of(
                new ActionSpec(
                        ActionPlanIntent.LISTING_OPTIMIZATION,
                        ActionType.PREPARE_LISTING_UPDATE,
                        ActionTargetType.CARD,
                        targetCardId,
                        "Prepare listing optimization pack",
                        "Prepare seller-reviewed listing improvements for the product with the largest content or competitor gap.",
                        Map.of("cardId", targetCardId, "nmId", targetNmId, "mode", "optimization"),
                        ActionPlanRiskLevel.MEDIUM,
                        Map.of()
                ),
                new ActionSpec(
                        ActionPlanIntent.AI_ANALYSIS,
                        ActionType.RUN_AI_ANALYSIS,
                        ActionTargetType.SHOP,
                        shop.getShopId(),
                        "Run optimization follow-up analysis",
                        "Run a slow-movers analysis to validate which products need conversion and listing fixes first.",
                        aiPayload(AiAnalysisIntent.SLOW_MOVERS, focusProducts),
                        ActionPlanRiskLevel.MEDIUM,
                        Map.of()
                )
        );

        return new GeneratedStrategy(
                StrategyType.OPTIMIZATION,
                "Close listing and market-position gaps before scaling",
                "Improve the products where SEO, competitor pressure, or weak conversion is holding back stronger commercial performance.",
                Math.max(priority, 65),
                ActionPlanRiskLevel.MEDIUM,
                StrategyTimeHorizon.MID,
                focusProducts,
                supportingSignals,
                actions
        );
    }

    private GeneratedStrategy buildTestingStrategy(WbShopEntity shop, Signals signals) {
        List<SeasonalOpportunityResponse> preSeason = signals.seasonalOpportunities().stream()
                .filter(item -> item.seasonalType() == SeasonalOpportunityType.PRE_SEASON_WARMUP)
                .limit(FOCUS_LIMIT)
                .toList();
        List<AdsIntelligenceResponse> testCandidates = signals.adsIntelligence().stream()
                .filter(item -> item.candidateType() == AdsCandidateType.SEASONAL_TEST_CANDIDATE)
                .limit(FOCUS_LIMIT)
                .toList();

        if (preSeason.isEmpty() && testCandidates.isEmpty()) {
            return null;
        }

        List<Map<String, Object>> focusProducts = mergeFocusProducts(
                preSeason.stream().map(item -> focusProduct(item.cardId(), item.nmId(), item.productTitle(), "pre_season", item.score())).toList(),
                testCandidates.stream().map(item -> focusProduct(item.cardId(), item.nmId(), item.productTitle(), "test_candidate", item.score())).toList()
        );
        int priority = clamp(Math.max(
                preSeason.stream().mapToInt(SeasonalOpportunityResponse::score).max().orElse(0),
                testCandidates.stream().mapToInt(AdsIntelligenceResponse::score).max().orElse(0)
        ));

        Map<String, Object> supportingSignals = baseSupportingSignals(signals);
        supportingSignals.put("preSeasonCount", preSeason.size());
        supportingSignals.put("testCandidateCount", testCandidates.size());

        Long targetCardId = (Long) focusProducts.getFirst().get("card_id");
        Long targetNmId = (Long) focusProducts.getFirst().get("nm_id");

        List<ActionSpec> actions = List.of(
                new ActionSpec(
                        ActionPlanIntent.ADS_STRATEGY,
                        ActionType.PREPARE_ADS_STRATEGY,
                        ActionTargetType.CARD,
                        targetCardId,
                        "Prepare controlled seasonal test",
                        "Prepare a small test plan for the product entering a stronger seasonal window.",
                        Map.of("cardId", targetCardId, "nmId", targetNmId, "mode", "test"),
                        ActionPlanRiskLevel.LOW,
                        Map.of()
                ),
                new ActionSpec(
                        ActionPlanIntent.AI_ANALYSIS,
                        ActionType.RUN_AI_ANALYSIS,
                        ActionTargetType.SHOP,
                        shop.getShopId(),
                        "Run seasonal test validation",
                        "Run a seasonal opportunity analysis before committing more spend to the test set.",
                        aiPayload(AiAnalysisIntent.SEASONAL_OPPORTUNITIES, focusProducts),
                        ActionPlanRiskLevel.MEDIUM,
                        Map.of()
                )
        );

        return new GeneratedStrategy(
                StrategyType.TESTING,
                "Test products that are entering a stronger window",
                "Use controlled tests to validate pre-season demand before turning those products into full growth plays.",
                Math.max(priority, 58),
                ActionPlanRiskLevel.LOW,
                StrategyTimeHorizon.SHORT,
                focusProducts,
                supportingSignals,
                actions
        );
    }

    private GeneratedStrategy buildDefensiveStrategy(WbShopEntity shop, Signals signals) {
        List<SeasonalOpportunityResponse> postSeason = signals.seasonalOpportunities().stream()
                .filter(item -> item.seasonalType() == SeasonalOpportunityType.POST_SEASON_DEPRIORITIZE)
                .limit(FOCUS_LIMIT)
                .toList();
        List<CompetitorInsightResponse> premiumPressure = signals.competitorInsights().stream()
                .filter(item -> item.pricePosition() == CompetitorPricePosition.PREMIUM
                        && (item.reviewStrength() == CompetitorStrength.WEAKER || item.contentStrength() == CompetitorStrength.WEAKER))
                .limit(FOCUS_LIMIT)
                .toList();

        if (postSeason.isEmpty() && premiumPressure.isEmpty()) {
            return null;
        }

        List<Map<String, Object>> focusProducts = mergeFocusProducts(
                postSeason.stream().map(item -> focusProduct(item.cardId(), item.nmId(), item.productTitle(), "post_season", item.score())).toList(),
                premiumPressure.stream().map(item -> focusProduct(item.cardId(), item.nmId(), item.productTitle(), "premium_pressure", item.score())).toList()
        );
        int priority = clamp(Math.max(
                postSeason.stream().mapToInt(SeasonalOpportunityResponse::score).max().orElse(0),
                premiumPressure.stream().mapToInt(CompetitorInsightResponse::score).max().orElse(0)
        ));

        Map<String, Object> supportingSignals = baseSupportingSignals(signals);
        supportingSignals.put("postSeasonCount", postSeason.size());
        supportingSignals.put("premiumPressureCount", premiumPressure.size());

        Long targetCardId = (Long) focusProducts.getFirst().get("card_id");
        Long targetNmId = (Long) focusProducts.getFirst().get("nm_id");

        List<ActionSpec> actions = List.of(
                new ActionSpec(
                        ActionPlanIntent.SYNC_OPERATIONS,
                        ActionType.REFRESH_SYNC,
                        ActionTargetType.SHOP,
                        shop.getShopId(),
                        "Refresh analytics before holding spend",
                        "Refresh shop analytics before making defensive budget cuts or delays.",
                        Map.of("scope", "analytics"),
                        ActionPlanRiskLevel.LOW,
                        Map.of()
                ),
                new ActionSpec(
                        ActionPlanIntent.ADS_STRATEGY,
                        ActionType.PREPARE_ADS_STRATEGY,
                        ActionTargetType.CARD,
                        targetCardId,
                        "Prepare hold/deprioritize plan",
                        "Prepare a seller-reviewed plan to reduce emphasis where seasonality or market proof has cooled.",
                        Map.of("cardId", targetCardId, "nmId", targetNmId, "mode", "hold"),
                        ActionPlanRiskLevel.LOW,
                        Map.of()
                )
        );

        return new GeneratedStrategy(
                StrategyType.DEFENSIVE,
                "Delay or avoid effort where the signal is fading",
                "Protect time and budget by deprioritizing products with cooling seasonal momentum or weak proof for a premium position.",
                Math.max(priority, 50),
                ActionPlanRiskLevel.LOW,
                StrategyTimeHorizon.MID,
                focusProducts,
                supportingSignals,
                actions
        );
    }

    private List<StrategyResponse> mapResponses(List<WbStrategyEntity> strategies) {
        if (strategies.isEmpty()) {
            return List.of();
        }

        Map<Long, WbStrategyEntity> strategyById = strategies.stream()
                .collect(Collectors.toMap(WbStrategyEntity::getId, Function.identity(), (left, right) -> left, LinkedHashMap::new));

        List<WbStrategyActionPlanEntity> links = strategyActionPlanRepository.findAllByStrategy_IdInOrderByStrategy_IdAscPositionAsc(strategyById.keySet());
        Map<Long, List<WbActionPlanEntity>> actionsByStrategyId = links.stream()
                .collect(Collectors.groupingBy(
                        link -> link.getStrategy().getId(),
                        LinkedHashMap::new,
                        Collectors.mapping(WbStrategyActionPlanEntity::getActionPlan, Collectors.toList())
                ));

        return strategies.stream()
                .map(strategy -> toResponse(strategy, actionsByStrategyId.getOrDefault(strategy.getId(), List.of())))
                .toList();
    }

    private StrategyResponse toResponse(WbStrategyEntity strategy, List<WbActionPlanEntity> actionPlans) {
        List<ActionPlanResponse> actionPlanResponses = actionPlans.stream()
                .map(actionPlanService::toResponse)
                .toList();

        return new StrategyResponse(
                strategy.getId(),
                strategy.getShop().getShopId(),
                strategy.getStrategyType(),
                strategy.getTitle(),
                strategy.getSummary(),
                strategy.getPriorityScore(),
                strategy.getRiskLevel(),
                strategy.getTimeHorizon(),
                strategy.getFocusProducts(),
                strategy.getSupportingSignals(),
                strategy.getStatus(),
                actionPlanResponses,
                strategy.getCreatedAt().toString(),
                strategy.getUpdatedAt().toString()
        );
    }

    private Map<String, Object> baseSupportingSignals(Signals signals) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("inventoryRiskCount", signals.inventoryRisks().size());
        map.put("openRecommendationCount", signals.recommendationHighlights().size());
        map.put("seoOpportunityCount", signals.seoOpportunities().size());
        map.put("adsIntelligenceCount", signals.adsIntelligence().size());
        map.put("seasonalOpportunityCount", signals.seasonalOpportunities().size());
        map.put("competitorInsightCount", signals.competitorInsights().size());
        if (signals.latestSnapshot() != null) {
            map.put("analyticsWindowStart", signals.latestSnapshot().getSelectedStartDate() == null ? null : signals.latestSnapshot().getSelectedStartDate().toString());
            map.put("analyticsWindowEnd", signals.latestSnapshot().getSelectedEndDate() == null ? null : signals.latestSnapshot().getSelectedEndDate().toString());
            map.put("analyticsCurrency", signals.latestSnapshot().getCurrency());
        }
        return map;
    }

    @SafeVarargs
    private final List<Map<String, Object>> mergeFocusProducts(List<Map<String, Object>>... lists) {
        LinkedHashMap<Long, Map<String, Object>> merged = new LinkedHashMap<>();
        for (List<Map<String, Object>> list : lists) {
            for (Map<String, Object> item : list) {
                Object nmIdObj = item.get("nm_id");
                if (!(nmIdObj instanceof Number number)) {
                    continue;
                }
                Long nmId = number.longValue();
                merged.putIfAbsent(nmId, item);
                if (merged.size() >= FOCUS_LIMIT) {
                    return List.copyOf(merged.values());
                }
            }
        }
        return List.copyOf(merged.values());
    }

    private Map<String, Object> focusProduct(Long cardId, Long nmId, String productTitle, String source, int score) {
        Map<String, Object> focus = new LinkedHashMap<>();
        focus.put("card_id", cardId);
        focus.put("nm_id", nmId);
        focus.put("product_title", productTitle);
        focus.put("source", source);
        focus.put("score", score);
        return focus;
    }

    private Map<String, Object> aiPayload(AiAnalysisIntent intent, List<Map<String, Object>> focusProducts) {
        List<Long> nmIds = focusProducts.stream()
                .map(item -> item.get("nm_id"))
                .filter(Number.class::isInstance)
                .map(Number.class::cast)
                .map(Number::longValue)
                .toList();
        return Map.of(
                "intent", intent.name(),
                "windowDays", 30,
                "limit", 5,
                "filters", Map.of("focusNmIds", nmIds)
        );
    }

    private void maybeAdd(List<GeneratedStrategy> generated, GeneratedStrategy strategy) {
        if (strategy != null && !strategy.focusProducts().isEmpty()) {
            generated.add(strategy);
        }
    }

    private GeneratedStrategy enrichStrategy(Map<ActionType, WbLearningSummaryEntity> actionTypeLearning,
                                             DecisionMarketIntelligenceService.MarketSignalSnapshot marketSnapshot,
                                             GeneratedStrategy strategy) {
        if (strategy == null) {
            return null;
        }

        String query = buildStrategyResearchQuery(strategy);
        ResearchAugmentationService.ResearchAugmentationBundle researchBundle = researchAugmentationService.retrieveForPath(
                ResearchAugmentationService.ResearchRuntimePath.STRATEGY_GENERATION,
                query
        );
        DecisionLearningService.DecisionLearningProfile learningProfile = decisionLearningService.strategyProfile(
                actionTypeLearning,
                strategy.actions().stream().map(ActionSpec::actionType).toList()
        );
        DecisionMarketIntelligenceService.DecisionMarketProfile marketProfile =
                decisionMarketIntelligenceService.strategyProfile(marketSnapshot, strategy.strategyType());
        int recommendationPressureCount = integerSignal(strategy.supportingSignals().get("openRecommendationCount"));
        MerchandisingDecisionService.MerchandisingDecisionProfile merchandisingProfile =
                merchandisingDecisionService.strategyProfile(
                        strategy.strategyType(),
                        recommendationPressureCount,
                        strategy.focusProducts(),
                        strategy.actions().stream().map(ActionSpec::actionType).toList(),
                        learningProfile,
                        marketProfile,
                        researchBundle
                );

        Map<String, Object> supportingSignals = new LinkedHashMap<>(strategy.supportingSignals());
        if (researchBundle.hasResearch()) {
            supportingSignals.putAll(researchBundle.toMetadata());
            supportingSignals.put("shopSignalSummary", summarizeShopSignalDrivers(strategy.supportingSignals()));
        }
        supportingSignals.put("learningBiasApplied", learningProfile.priorityAdjustment());
        supportingSignals.put("learningBiasReason", learningProfile.influenceSummary());
        supportingSignals.put("learningScopesUsed", learningProfile.usedSignals());
        supportingSignals.put("learningInfluenceSummary", learningProfile.influenceSummary());
        supportingSignals.put("learningSignalCount", learningProfile.signalCount());
        supportingSignals.put("learningConfidenceAdjustment", learningProfile.confidenceAdjustment());
        supportingSignals.put("competitorInfluenceSummary", marketProfile.competitorInfluenceSummary());
        supportingSignals.put("competitorSignalStrength", marketProfile.competitorSignalStrength());
        supportingSignals.put("marketTrendSummary", marketProfile.marketTrendSummary());
        supportingSignals.put("marketTrendSignalStrength", marketProfile.marketTrendSignalStrength());
        supportingSignals.put("marketIntelligenceSignalsUsed", marketProfile.usedSignals());
        supportingSignals.put("marketIntelligencePriorityAdjustment", marketProfile.priorityAdjustment());
        supportingSignals.putAll(merchandisingProfile.toMetadata());
        ActionPlanningService.StrategyPlanningProfile planningProfile = actionPlanningService.planStrategyActions(
                strategy.strategyType(),
                recommendationPressureCount,
                strategy.actions().stream()
                        .map(action -> new ActionPlanningService.CandidateAction(
                                action.intent(),
                                action.actionType(),
                                action.targetType(),
                                action.targetId(),
                                action.title(),
                                action.reasonSummary(),
                                action.payload(),
                                action.riskLevel()
                        ))
                        .toList(),
                learningProfile,
                marketProfile,
                merchandisingProfile,
                researchBundle
        );
        supportingSignals.put("planningInfluenceSummary", planningProfile.influenceSummary());
        supportingSignals.put("planningSignalCount", planningProfile.signalCount());
        supportingSignals.put("planningSignalGroups", planningProfile.signalGroups());
        supportingSignals.put("plannedActionOrder", planningProfile.recommendedActionTypeOrder());

        String summary = strategy.summary();
        if (marketProfile.competitorSignalStrength() > 0) {
            summary += " Competitor context: " + marketProfile.competitorInfluenceSummary();
        }
        if (marketProfile.marketTrendSignalStrength() > 0) {
            summary += " Market trend: " + marketProfile.marketTrendSummary();
        }
        if (researchBundle.hasResearch() && researchBundle.researchInfluenceSummary() != null) {
            summary += " " + researchBundle.researchInfluenceSummary();
        }
        if (merchandisingProfile.opportunitySummary() != null && !merchandisingProfile.opportunitySummary().isBlank()) {
            summary += " Merchandising: " + merchandisingProfile.opportunitySummary();
        }
        if (!planningProfile.influenceSummary().isBlank()) {
            summary += " Planning: " + planningProfile.influenceSummary();
        }

        int priority = clamp(strategy.priorityScore()
                + learningProfile.priorityAdjustment()
                + marketProfile.priorityAdjustment()
                + merchandisingProfile.priorityAdjustment());
        List<ActionSpec> plannedActions = planningProfile.actions().stream()
                .map(planned -> new ActionSpec(
                        planned.candidate().intent(),
                        planned.candidate().actionType(),
                        planned.candidate().targetType(),
                        planned.candidate().targetId(),
                        planned.candidate().title(),
                        planned.candidate().reasonSummary(),
                        planned.candidate().payload(),
                        planned.candidate().riskLevel(),
                        planned.planningDetails()
                ))
                .toList();

        return new GeneratedStrategy(
                strategy.strategyType(),
                strategy.title(),
                summary,
                priority,
                strategy.riskLevel(),
                strategy.timeHorizon(),
                strategy.focusProducts(),
                supportingSignals,
                plannedActions
        );
    }

    private int integerSignal(Object value) {
        return value instanceof Number number ? number.intValue() : 0;
    }

    private GeneratedStrategy applyLearningBias(Map<ActionType, WbLearningSummaryEntity> actionTypeLearning,
                                                GeneratedStrategy strategy) {
        if (strategy == null || strategy.actions().isEmpty()) {
            return strategy;
        }

        DecisionLearningService.DecisionLearningProfile profile = decisionLearningService.strategyProfile(
                actionTypeLearning,
                strategy.actions().stream().map(ActionSpec::actionType).toList()
        );
        Map<String, Object> supportingSignals = new LinkedHashMap<>(strategy.supportingSignals());
        supportingSignals.put("learningBiasApplied", profile.priorityAdjustment());
        supportingSignals.put("learningBiasReason", profile.influenceSummary());
        supportingSignals.put("learningScopesUsed", profile.usedSignals());
        supportingSignals.put("learningInfluenceSummary", profile.influenceSummary());
        supportingSignals.put("learningSignalCount", profile.signalCount());
        supportingSignals.put("learningConfidenceAdjustment", profile.confidenceAdjustment());

        return new GeneratedStrategy(
                strategy.strategyType(),
                strategy.title(),
                strategy.summary(),
                clamp(strategy.priorityScore() + profile.priorityAdjustment()),
                strategy.riskLevel(),
                strategy.timeHorizon(),
                strategy.focusProducts(),
                supportingSignals,
                strategy.actions()
        );
    }

    private GeneratedStrategy applyMarketIntelligence(DecisionMarketIntelligenceService.MarketSignalSnapshot marketSnapshot,
                                                      GeneratedStrategy strategy) {
        if (strategy == null) {
            return null;
        }

        DecisionMarketIntelligenceService.DecisionMarketProfile profile =
                decisionMarketIntelligenceService.strategyProfile(marketSnapshot, strategy.strategyType());
        Map<String, Object> supportingSignals = new LinkedHashMap<>(strategy.supportingSignals());
        supportingSignals.put("competitorInfluenceSummary", profile.competitorInfluenceSummary());
        supportingSignals.put("competitorSignalStrength", profile.competitorSignalStrength());
        supportingSignals.put("marketTrendSummary", profile.marketTrendSummary());
        supportingSignals.put("marketTrendSignalStrength", profile.marketTrendSignalStrength());
        supportingSignals.put("marketIntelligenceSignalsUsed", profile.usedSignals());
        supportingSignals.put("marketIntelligencePriorityAdjustment", profile.priorityAdjustment());

        String summary = strategy.summary();
        if (profile.competitorSignalStrength() > 0) {
            summary += " Competitor context: " + profile.competitorInfluenceSummary();
        }
        if (profile.marketTrendSignalStrength() > 0) {
            summary += " Market trend: " + profile.marketTrendSummary();
        }

        return new GeneratedStrategy(
                strategy.strategyType(),
                strategy.title(),
                summary,
                clamp(strategy.priorityScore() + profile.priorityAdjustment()),
                strategy.riskLevel(),
                strategy.timeHorizon(),
                strategy.focusProducts(),
                supportingSignals,
                strategy.actions()
        );
    }

    private GeneratedStrategy applyResearchAugmentation(GeneratedStrategy strategy) {
        if (strategy == null) {
            return null;
        }

        String query = buildStrategyResearchQuery(strategy);
        ResearchAugmentationService.ResearchAugmentationBundle bundle = researchAugmentationService.retrieveForPath(
                ResearchAugmentationService.ResearchRuntimePath.STRATEGY_GENERATION,
                query
        );
        if (!bundle.hasResearch()) {
            return strategy;
        }

        Map<String, Object> supportingSignals = new LinkedHashMap<>(strategy.supportingSignals());
        supportingSignals.putAll(bundle.toMetadata());
        supportingSignals.put("shopSignalSummary", summarizeShopSignalDrivers(strategy.supportingSignals()));

        return new GeneratedStrategy(
                strategy.strategyType(),
                strategy.title(),
                strategy.summary() + " " + bundle.researchInfluenceSummary(),
                strategy.priorityScore(),
                strategy.riskLevel(),
                strategy.timeHorizon(),
                strategy.focusProducts(),
                supportingSignals,
                strategy.actions()
        );
    }

    private String buildStrategyResearchQuery(GeneratedStrategy strategy) {
        String focusTitles = strategy.focusProducts().stream()
                .map(item -> Objects.toString(item.get("product_title"), ""))
                .filter(title -> !title.isBlank())
                .distinct()
                .limit(2)
                .collect(Collectors.joining(" "));
        return switch (strategy.strategyType()) {
            case RECOVERY -> "inventory recovery low stock restock conversion blockers " + focusTitles;
            case GROWTH -> "growth scale promotion readiness seasonal demand " + focusTitles;
            case OPTIMIZATION -> "listing optimization seo competitor gaps content images reviews " + focusTitles;
            case TESTING -> "controlled test pre season demand validation " + focusTitles;
            case DEFENSIVE -> "defensive deprioritize premium proof weak momentum " + focusTitles;
        };
    }

    private String summarizeShopSignalDrivers(Map<String, Object> supportingSignals) {
        List<String> parts = new ArrayList<>();
        addSignalPart(parts, "inventoryRiskCount", supportingSignals.get("inventoryRiskCount"));
        addSignalPart(parts, "openRecommendationCount", supportingSignals.get("openRecommendationCount"));
        addSignalPart(parts, "seoOpportunityCount", supportingSignals.get("seoOpportunityCount"));
        addSignalPart(parts, "adsIntelligenceCount", supportingSignals.get("adsIntelligenceCount"));
        addSignalPart(parts, "seasonalOpportunityCount", supportingSignals.get("seasonalOpportunityCount"));
        addSignalPart(parts, "competitorInsightCount", supportingSignals.get("competitorInsightCount"));
        return String.join(", ", parts);
    }

    private void addSignalPart(List<String> parts, String label, Object value) {
        if (value instanceof Number number) {
            parts.add(label + "=" + number.intValue());
        }
    }

    private int clamp(int value) {
        return Math.max(0, Math.min(value, 100));
    }

    private record Signals(
            List<InventoryRiskResponse> inventoryRisks,
            List<WbRecommendationRepository.RecommendationHighlightProjection> recommendationHighlights,
            List<SeoOpportunityResponse> seoOpportunities,
            List<AdsIntelligenceResponse> adsIntelligence,
            List<SeasonalOpportunityResponse> seasonalOpportunities,
            List<CompetitorInsightResponse> competitorInsights,
            WbAnalyticsProductSnapshotEntity latestSnapshot
    ) {
    }

    private record GeneratedStrategy(
            StrategyType strategyType,
            String title,
            String summary,
            int priorityScore,
            ActionPlanRiskLevel riskLevel,
            StrategyTimeHorizon timeHorizon,
            List<Map<String, Object>> focusProducts,
            Map<String, Object> supportingSignals,
            List<ActionSpec> actions
    ) {
    }

    private record ActionSpec(
            ActionPlanIntent intent,
            ActionType actionType,
            ActionTargetType targetType,
            Long targetId,
            String title,
            String reasonSummary,
            Map<String, Object> payload,
            ActionPlanRiskLevel riskLevel,
            Map<String, Object> planningDetails
    ) {
    }
}
