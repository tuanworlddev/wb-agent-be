package com.tuandev.wb_agent_be.service;

import com.tuandev.wb_agent_be.domain.dto.problem.SkuProblemListResponse;
import com.tuandev.wb_agent_be.domain.dto.problem.SkuProblemResponse;
import com.tuandev.wb_agent_be.domain.dto.problem.SkuProblemSort;
import com.tuandev.wb_agent_be.domain.dto.problem.SkuProblemSummaryResponse;
import com.tuandev.wb_agent_be.domain.entity.AdsReadinessLevel;
import com.tuandev.wb_agent_be.domain.entity.SeasonalTrendDirection;
import com.tuandev.wb_agent_be.domain.entity.SkuProblemSeverity;
import com.tuandev.wb_agent_be.domain.entity.SkuProblemStatus;
import com.tuandev.wb_agent_be.domain.entity.SkuProblemType;
import com.tuandev.wb_agent_be.domain.entity.WbAdsIntelligenceEntity;
import com.tuandev.wb_agent_be.domain.entity.WbAnalyticsProductSnapshotEntity;
import com.tuandev.wb_agent_be.domain.entity.WbCardEntity;
import com.tuandev.wb_agent_be.domain.entity.WbRecommendationEntity;
import com.tuandev.wb_agent_be.domain.entity.WbSeasonalOpportunityEntity;
import com.tuandev.wb_agent_be.domain.entity.WbSeoOpportunityEntity;
import com.tuandev.wb_agent_be.domain.entity.WbShopEntity;
import com.tuandev.wb_agent_be.domain.entity.WbSkuProblemEntity;
import com.tuandev.wb_agent_be.domain.repository.WbAdsIntelligenceRepository;
import com.tuandev.wb_agent_be.domain.repository.WbAnalyticsProductSnapshotRepository;
import com.tuandev.wb_agent_be.domain.repository.WbCardRepository;
import com.tuandev.wb_agent_be.domain.repository.WbRecommendationRepository;
import com.tuandev.wb_agent_be.domain.repository.WbSeasonalOpportunityRepository;
import com.tuandev.wb_agent_be.domain.repository.WbSeoOpportunityRepository;
import com.tuandev.wb_agent_be.domain.repository.WbSkuProblemRepository;
import com.tuandev.wb_agent_be.domain.repository.WbStockLevelRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class SkuProblemDetectionService {

    private static final int LOW_CONVERSION_OPEN_THRESHOLD = 50;
    private static final int LOW_CONVERSION_ADD_TO_CART_THRESHOLD = 7;
    private static final int LOW_CONVERSION_CART_TO_ORDER_THRESHOLD = 15;
    private static final int HIGH_STOCK_UNITS_THRESHOLD = 20;
    private static final int HIGH_STOCK_LOW_SALES_ORDER_THRESHOLD = 1;
    private static final int SEO_WEAK_SCORE_THRESHOLD = 60;
    private static final int ADS_BLOCKED_SCORE_THRESHOLD = 45;
    private static final int SEASONAL_DROP_SCORE_THRESHOLD = 55;

    private final ShopService shopService;
    private final WbSkuProblemRepository skuProblemRepository;
    private final WbCardRepository cardRepository;
    private final WbStockLevelRepository stockLevelRepository;
    private final WbAnalyticsProductSnapshotRepository snapshotRepository;
    private final WbSeoOpportunityRepository seoOpportunityRepository;
    private final WbAdsIntelligenceRepository adsIntelligenceRepository;
    private final WbSeasonalOpportunityRepository seasonalOpportunityRepository;
    private final WbRecommendationRepository recommendationRepository;
    private final InventoryRiskService inventoryRiskService;
    private final SkuProblemRecommendationBridgeService skuProblemRecommendationBridgeService;

    @Transactional
    public SkuProblemSummaryResponse recompute(Long userId, Long shopId) {
        WbShopEntity shop = shopService.getOwnedShopOrThrow(userId, shopId);
        recomputeForShop(shop);
        return buildSummary(shopId);
    }

    public SkuProblemListResponse listProblems(Long userId,
                                               Long shopId,
                                               SkuProblemType problemType,
                                               SkuProblemSeverity severity,
                                               SkuProblemStatus status,
                                               Long nmId,
                                               SkuProblemSort sort,
                                               int page,
                                               int size) {
        shopService.getOwnedShopOrThrow(userId, shopId);
        int normalizedPage = Math.max(page, 0);
        int normalizedSize = Math.min(Math.max(size, 1), 100);
        SkuProblemSort normalizedSort = sort == null ? SkuProblemSort.SCORE_DESC : sort;
        Page<WbSkuProblemEntity> result = skuProblemRepository.findFilteredByShopId(
                shopId,
                problemType,
                severity,
                status,
                nmId,
                PageRequest.of(normalizedPage, normalizedSize, sortFor(normalizedSort))
        );

        return new SkuProblemListResponse(
                result.getContent().stream().map(this::toResponse).toList(),
                result.getNumber(),
                result.getSize(),
                result.getTotalElements(),
                result.getTotalPages(),
                normalizedSort
        );
    }

    public SkuProblemSummaryResponse getSummary(Long userId, Long shopId) {
        shopService.getOwnedShopOrThrow(userId, shopId);
        return buildSummary(shopId);
    }

    public SkuProblemResponse getProblem(Long userId, Long shopId, Long id) {
        shopService.getOwnedShopOrThrow(userId, shopId);
        return skuProblemRepository.findByIdAndShop_ShopId(id, shopId)
                .map(this::toResponse)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "SKU problem not found"));
    }

    @Transactional
    void recomputeForShop(WbShopEntity shop) {
        Long shopId = shop.getShopId();
        OffsetDateTime now = OffsetDateTime.now();
        int lowStockThreshold = inventoryRiskService.lowStockThreshold();

        Map<Long, WbCardEntity> cardsByNmId = cardRepository.findAllByShop_ShopIdOrderByNmIdAsc(shopId).stream()
                .collect(Collectors.toMap(WbCardEntity::getNmId, card -> card, (left, right) -> left, LinkedHashMap::new));
        Map<Long, WbStockLevelRepository.InventoryRiskSignalProjection> inventoryByNmId = stockLevelRepository
                .findInventoryRiskSignalsByShopId(shopId, lowStockThreshold)
                .stream()
                .collect(Collectors.toMap(WbStockLevelRepository.InventoryRiskSignalProjection::getNmId, signal -> signal));

        Optional<WbAnalyticsProductSnapshotEntity> latestWindow = snapshotRepository.findTopByShop_ShopIdOrderBySelectedEndDateDescIdDesc(shopId);
        Map<Long, WbAnalyticsProductSnapshotEntity> snapshotsByNmId = latestWindow
                .map(window -> snapshotRepository.findAllByShop_ShopIdOrderByNmIdAsc(shopId).stream()
                        .filter(snapshot -> sameWindow(snapshot, window))
                        .collect(Collectors.toMap(WbAnalyticsProductSnapshotEntity::getNmId, snapshot -> snapshot, (left, right) -> left, LinkedHashMap::new)))
                .orElseGet(LinkedHashMap::new);
        Map<Long, WbSeoOpportunityEntity> seoByNmId = seoOpportunityRepository.findAllByShop_ShopId(shopId).stream()
                .collect(Collectors.toMap(WbSeoOpportunityEntity::getNmId, entity -> entity, this::higherScoreSeo));
        Map<Long, WbAdsIntelligenceEntity> adsByNmId = adsIntelligenceRepository.findAllByShop_ShopId(shopId).stream()
                .collect(Collectors.toMap(WbAdsIntelligenceEntity::getNmId, entity -> entity, this::higherScoreAds));
        Map<Long, WbSeasonalOpportunityEntity> seasonalByNmId = seasonalOpportunityRepository.findAllByShop_ShopId(shopId).stream()
                .collect(Collectors.toMap(WbSeasonalOpportunityEntity::getNmId, entity -> entity, this::higherScoreSeasonal));

        Map<String, WbSkuProblemEntity> existingByKey = skuProblemRepository.findAllByShop_ShopId(shopId).stream()
                .collect(Collectors.toMap(this::keyOf, problem -> problem, (left, right) -> left, LinkedHashMap::new));

        List<WbSkuProblemEntity> toSave = new ArrayList<>();
        Set<String> activeKeys = new java.util.HashSet<>();

        for (WbCardEntity card : cardsByNmId.values()) {
            WbStockLevelRepository.InventoryRiskSignalProjection inventory = inventoryByNmId.get(card.getNmId());
            WbAnalyticsProductSnapshotEntity snapshot = snapshotsByNmId.get(card.getNmId());
            WbSeoOpportunityEntity seo = seoByNmId.get(card.getNmId());
            WbAdsIntelligenceEntity ads = adsByNmId.get(card.getNmId());
            WbSeasonalOpportunityEntity seasonal = seasonalByNmId.get(card.getNmId());

            addComputedProblem(computeOutOfStockRisk(shop, card, inventory, snapshot, lowStockThreshold, now, existingByKey), toSave, activeKeys);
            addComputedProblem(computeHighStockLowSales(shop, card, inventory, snapshot, now, existingByKey), toSave, activeKeys);
            addComputedProblem(computeLowConversion(shop, card, snapshot, seo, now, existingByKey), toSave, activeKeys);
            addComputedProblem(computeSeoWeak(shop, card, seo, now, existingByKey), toSave, activeKeys);
            addComputedProblem(computeAdsBlocked(shop, card, ads, now, existingByKey), toSave, activeKeys);
            addComputedProblem(computeSeasonalMomentumDrop(shop, card, seasonal, now, existingByKey), toSave, activeKeys);
        }

        for (Map.Entry<String, WbSkuProblemEntity> entry : existingByKey.entrySet()) {
            if (!activeKeys.contains(entry.getKey())) {
                WbSkuProblemEntity stale = entry.getValue();
                if (stale.getStatus() != SkuProblemStatus.RESOLVED) {
                    stale.setStatus(SkuProblemStatus.RESOLVED);
                    stale.setResolvedAt(now);
                    stale.setUpdatedAt(now);
                    toSave.add(stale);
                }
            }
        }

        if (!toSave.isEmpty()) {
            List<WbSkuProblemEntity> saved = skuProblemRepository.saveAll(toSave);
            skuProblemRecommendationBridgeService.syncProblemRecommendations(shop, saved);
        }
    }

    private void addComputedProblem(WbSkuProblemEntity entity,
                                    Collection<WbSkuProblemEntity> toSave,
                                    Set<String> activeKeys) {
        if (entity == null) {
            return;
        }
        toSave.add(entity);
        activeKeys.add(keyOf(entity));
    }

    private WbSkuProblemEntity computeOutOfStockRisk(WbShopEntity shop,
                                                     WbCardEntity card,
                                                     WbStockLevelRepository.InventoryRiskSignalProjection inventory,
                                                     WbAnalyticsProductSnapshotEntity snapshot,
                                                     int lowStockThreshold,
                                                     OffsetDateTime now,
                                                     Map<String, WbSkuProblemEntity> existingByKey) {
        if (inventory == null) {
            return null;
        }
        long totalUnits = safeLong(inventory.getTotalUnits());
        long zeroStockSizes = safeLong(inventory.getZeroStockSizes());
        long trackedSizes = safeLong(inventory.getTrackedSizes());
        boolean demandPresent = snapshot != null && safeLong(snapshot.getSelectedOpenCount()) >= 25;
        if (totalUnits > lowStockThreshold && zeroStockSizes == 0) {
            return null;
        }
        int score = clamp(65
                + (totalUnits <= 0 ? 20 : 0)
                + (zeroStockSizes == trackedSizes && trackedSizes > 0 ? 10 : 0)
                + (demandPresent ? 10 : 0));
        return upsertProblem(
                shop,
                card,
                SkuProblemType.OUT_OF_STOCK_RISK,
                score,
                "Stock risk is blocking this SKU",
                "Current stock is too thin for the observed demand level.",
                "Aggregated stock is %d units across %d tracked sizes, with %d zero-stock sizes.%s"
                        .formatted(totalUnits, trackedSizes, zeroStockSizes, demandPresent ? " Recent traffic increases urgency." : ""),
                "REFRESH_SYNC",
                snapshot == null ? null : snapshot.getSelectedStartDate(),
                snapshot == null ? null : snapshot.getSelectedEndDate(),
                new LinkedHashMap<>(Map.of(
                        "totalUnits", totalUnits,
                        "trackedSizes", trackedSizes,
                        "zeroStockSizes", zeroStockSizes,
                        "lowStockThresholdUsed", lowStockThreshold,
                        "recentOpenCount", snapshot == null ? 0L : safeLong(snapshot.getSelectedOpenCount()),
                        "recentOrderCount", snapshot == null ? 0L : safeLong(snapshot.getSelectedOrderCount()),
                        "suggestedActionType", "REFRESH_SYNC"
                )),
                now,
                existingByKey
        );
    }

    private WbSkuProblemEntity computeHighStockLowSales(WbShopEntity shop,
                                                        WbCardEntity card,
                                                        WbStockLevelRepository.InventoryRiskSignalProjection inventory,
                                                        WbAnalyticsProductSnapshotEntity snapshot,
                                                        OffsetDateTime now,
                                                        Map<String, WbSkuProblemEntity> existingByKey) {
        if (inventory == null || snapshot == null) {
            return null;
        }
        long totalUnits = safeLong(inventory.getTotalUnits());
        long orderCount = safeLong(snapshot.getSelectedOrderCount());
        int cartToOrderPercent = safeInt(snapshot.getSelectedCartToOrderPercent());
        if (totalUnits < HIGH_STOCK_UNITS_THRESHOLD || orderCount > HIGH_STOCK_LOW_SALES_ORDER_THRESHOLD || cartToOrderPercent >= 15) {
            return null;
        }
        int score = clamp(50
                + Math.min(25, (int) totalUnits)
                + (orderCount == 0 ? 15 : 8)
                + (cartToOrderPercent < 10 ? 10 : 5));
        return upsertProblem(
                shop,
                card,
                SkuProblemType.HIGH_STOCK_LOW_SALES,
                score,
                "Stock is building while sales stay weak",
                "This SKU is carrying enough units to matter, but the latest window did not convert that inventory into sales.",
                "Stock is %d units while the latest analytics window shows %d orders and cart-to-order at %d%%."
                        .formatted(totalUnits, orderCount, cartToOrderPercent),
                "RUN_AI_ANALYSIS",
                snapshot.getSelectedStartDate(),
                snapshot.getSelectedEndDate(),
                new LinkedHashMap<>(Map.of(
                        "totalUnits", totalUnits,
                        "selectedOrderCount", orderCount,
                        "selectedOpenCount", safeLong(snapshot.getSelectedOpenCount()),
                        "selectedCartToOrderPercent", cartToOrderPercent,
                        "suggestedActionType", "RUN_AI_ANALYSIS"
                )),
                now,
                existingByKey
        );
    }

    private WbSkuProblemEntity computeLowConversion(WbShopEntity shop,
                                                    WbCardEntity card,
                                                    WbAnalyticsProductSnapshotEntity snapshot,
                                                    WbSeoOpportunityEntity seo,
                                                    OffsetDateTime now,
                                                    Map<String, WbSkuProblemEntity> existingByKey) {
        if (snapshot == null) {
            return null;
        }
        long openCount = safeLong(snapshot.getSelectedOpenCount());
        int addToCartPercent = safeInt(snapshot.getSelectedAddToCartPercent());
        int cartToOrderPercent = safeInt(snapshot.getSelectedCartToOrderPercent());
        if (openCount < LOW_CONVERSION_OPEN_THRESHOLD
                || addToCartPercent >= LOW_CONVERSION_ADD_TO_CART_THRESHOLD
                || cartToOrderPercent >= LOW_CONVERSION_CART_TO_ORDER_THRESHOLD) {
            return null;
        }
        String suggestedAction = seo != null && safeInt(seo.getScore()) >= SEO_WEAK_SCORE_THRESHOLD
                ? "PREPARE_LISTING_UPDATE"
                : "RUN_AI_ANALYSIS";
        int score = clamp(48
                + Math.min(20, (int) (openCount / 10))
                + (addToCartPercent < 5 ? 15 : 8)
                + (cartToOrderPercent < 10 ? 15 : 8));
        return upsertProblem(
                shop,
                card,
                SkuProblemType.LOW_CONVERSION,
                score,
                "Traffic is arriving but not converting",
                "This SKU has enough visibility to matter, but the current funnel remains too weak.",
                "The latest window shows %d opens, add-to-cart at %d%%, and cart-to-order at %d%%."
                        .formatted(openCount, addToCartPercent, cartToOrderPercent),
                suggestedAction,
                snapshot.getSelectedStartDate(),
                snapshot.getSelectedEndDate(),
                new LinkedHashMap<>(Map.of(
                        "selectedOpenCount", openCount,
                        "selectedAddToCartPercent", addToCartPercent,
                        "selectedCartToOrderPercent", cartToOrderPercent,
                        "seoWeakScore", seo == null ? 0 : safeInt(seo.getScore()),
                        "suggestedActionType", suggestedAction
                )),
                now,
                existingByKey
        );
    }

    private WbSkuProblemEntity computeSeoWeak(WbShopEntity shop,
                                              WbCardEntity card,
                                              WbSeoOpportunityEntity seo,
                                              OffsetDateTime now,
                                              Map<String, WbSkuProblemEntity> existingByKey) {
        if (seo == null || safeInt(seo.getScore()) < SEO_WEAK_SCORE_THRESHOLD) {
            return null;
        }
        return upsertProblem(
                shop,
                card,
                SkuProblemType.SEO_WEAK,
                seo.getScore(),
                "Listing quality is holding this SKU back",
                "Persisted SEO scoring shows a listing-quality problem strong enough to treat as an active SKU issue.",
                seo.getReasonSummary(),
                "PREPARE_LISTING_UPDATE",
                seo.getSelectedStartDate(),
                seo.getSelectedEndDate(),
                extendSignals(seo.getSignals(), "suggestedActionType", "PREPARE_LISTING_UPDATE"),
                now,
                existingByKey
        );
    }

    private WbSkuProblemEntity computeAdsBlocked(WbShopEntity shop,
                                                 WbCardEntity card,
                                                 WbAdsIntelligenceEntity ads,
                                                 OffsetDateTime now,
                                                 Map<String, WbSkuProblemEntity> existingByKey) {
        if (ads == null || ads.getReadinessLevel() != AdsReadinessLevel.BLOCKED || safeInt(ads.getScore()) < ADS_BLOCKED_SCORE_THRESHOLD) {
            return null;
        }
        return upsertProblem(
                shop,
                card,
                SkuProblemType.ADS_BLOCKED_BY_READINESS,
                ads.getScore(),
                "This SKU is not ready for promotion",
                "Persisted ads-readiness state shows that promotion should wait until this SKU is fixed.",
                ads.getReasonSummary(),
                "PREPARE_ADS_STRATEGY",
                ads.getSelectedStartDate(),
                ads.getSelectedEndDate(),
                extendSignals(ads.getSupportingSignals(), "suggestedActionType", "PREPARE_ADS_STRATEGY"),
                now,
                existingByKey
        );
    }

    private WbSkuProblemEntity computeSeasonalMomentumDrop(WbShopEntity shop,
                                                           WbCardEntity card,
                                                           WbSeasonalOpportunityEntity seasonal,
                                                           OffsetDateTime now,
                                                           Map<String, WbSkuProblemEntity> existingByKey) {
        if (seasonal == null
                || seasonal.getTrendDirection() != SeasonalTrendDirection.FALLING
                || safeInt(seasonal.getScore()) < SEASONAL_DROP_SCORE_THRESHOLD) {
            return null;
        }
        return upsertProblem(
                shop,
                card,
                SkuProblemType.SEASONAL_MOMENTUM_DROP,
                seasonal.getScore(),
                "Seasonal demand momentum is weakening",
                "Seasonal scoring shows that this SKU is losing momentum and may need a defensive adjustment.",
                seasonal.getReasonSummary(),
                "RUN_AI_ANALYSIS",
                seasonal.getSelectedStartDate(),
                seasonal.getSelectedEndDate(),
                extendSignals(seasonal.getSupportingSignals(), "suggestedActionType", "RUN_AI_ANALYSIS"),
                now,
                existingByKey
        );
    }

    private WbSkuProblemEntity upsertProblem(WbShopEntity shop,
                                             WbCardEntity card,
                                             SkuProblemType problemType,
                                             int score,
                                             String title,
                                             String summary,
                                             String reason,
                                             String suggestedAction,
                                             LocalDate sourceWindowStartDate,
                                             LocalDate sourceWindowEndDate,
                                             Map<String, Object> signals,
                                             OffsetDateTime now,
                                             Map<String, WbSkuProblemEntity> existingByKey) {
        String key = keyOf(shop.getShopId(), card.getNmId(), problemType);
        WbSkuProblemEntity entity = existingByKey.getOrDefault(key, new WbSkuProblemEntity());
        boolean isNew = entity.getId() == null;
        if (isNew) {
            entity.setShop(shop);
            entity.setCard(card);
            entity.setNmId(card.getNmId());
            entity.setProblemType(problemType);
            entity.setFirstDetectedAt(now);
            entity.setCreatedAt(now);
        }
        entity.setSeverity(severityFor(score));
        entity.setScore(score);
        entity.setTitle(title);
        entity.setSummary(summary);
        entity.setReason(reason);
        entity.setSuggestedAction(suggestedAction);
        entity.setSourceWindowStartDate(sourceWindowStartDate);
        entity.setSourceWindowEndDate(sourceWindowEndDate);
        entity.setSignals(signals);
        entity.setStatus(entity.getStatus() == SkuProblemStatus.ACKNOWLEDGED ? SkuProblemStatus.ACKNOWLEDGED : SkuProblemStatus.OPEN);
        entity.setLastDetectedAt(now);
        entity.setResolvedAt(null);
        entity.setUpdatedAt(now);
        return entity;
    }

    private SkuProblemSummaryResponse buildSummary(Long shopId) {
        Map<String, Long> countsBySeverity = new LinkedHashMap<>();
        for (SkuProblemSeverity severity : SkuProblemSeverity.values()) {
            countsBySeverity.put(severity.name(), 0L);
        }
        skuProblemRepository.countBySeverity(shopId, SkuProblemStatus.OPEN)
                .forEach(item -> countsBySeverity.put(item.getSeverity().name(), item.getTotal()));

        Map<String, Long> countsByProblemType = new LinkedHashMap<>();
        for (SkuProblemType problemType : SkuProblemType.values()) {
            countsByProblemType.put(problemType.name(), 0L);
        }
        skuProblemRepository.countByType(shopId, SkuProblemStatus.OPEN)
                .forEach(item -> countsByProblemType.put(item.getProblemType().name(), item.getTotal()));

        List<SkuProblemResponse> topCritical = skuProblemRepository.findTop5ByShop_ShopIdAndStatusOrderByScoreDescUpdatedAtDesc(
                        shopId,
                        SkuProblemStatus.OPEN
                ).stream()
                .filter(item -> item.getSeverity() == SkuProblemSeverity.CRITICAL || item.getSeverity() == SkuProblemSeverity.HIGH)
                .limit(5)
                .map(this::toResponse)
                .toList();

        return new SkuProblemSummaryResponse(
                skuProblemRepository.countByShop_ShopIdAndStatus(shopId, SkuProblemStatus.OPEN),
                countsBySeverity,
                countsByProblemType,
                topCritical
        );
    }

    private SkuProblemResponse toResponse(WbSkuProblemEntity entity) {
        String dedupeKey = skuProblemRecommendationBridgeService.buildDedupeKey(entity);
        SkuProblemResponse.RelatedRecommendation relatedRecommendation = recommendationRepository
                .findFirstByShop_ShopIdAndDedupeKeyOrderByCreatedAtDesc(entity.getShop().getShopId(), dedupeKey)
                .map(recommendation -> new SkuProblemResponse.RelatedRecommendation(
                        recommendation.getId(),
                        recommendation.getStatus().name(),
                        recommendation.getPriority().name(),
                        recommendation.getTitle()
                ))
                .orElse(null);

        return new SkuProblemResponse(
                entity.getId(),
                entity.getShop().getShopId(),
                entity.getCard().getId(),
                entity.getNmId(),
                entity.getProblemType(),
                entity.getSeverity(),
                safeInt(entity.getScore()),
                entity.getTitle(),
                entity.getSummary(),
                entity.getReason(),
                entity.getSuggestedAction(),
                formatDate(entity.getSourceWindowStartDate()),
                formatDate(entity.getSourceWindowEndDate()),
                entity.getSignals() == null ? Map.of() : entity.getSignals(),
                entity.getStatus(),
                formatTimestamp(entity.getFirstDetectedAt()),
                formatTimestamp(entity.getLastDetectedAt()),
                formatTimestamp(entity.getResolvedAt()),
                formatTimestamp(entity.getCreatedAt()),
                formatTimestamp(entity.getUpdatedAt()),
                entity.getCard().getTitle(),
                Boolean.TRUE.equals(entity.getCard().getIsActive()),
                entity.getCard().getBrand(),
                entity.getCard().getSubjectName(),
                relatedRecommendation
        );
    }

    private boolean sameWindow(WbAnalyticsProductSnapshotEntity snapshot, WbAnalyticsProductSnapshotEntity latestWindow) {
        return java.util.Objects.equals(snapshot.getSelectedStartDate(), latestWindow.getSelectedStartDate())
                && java.util.Objects.equals(snapshot.getSelectedEndDate(), latestWindow.getSelectedEndDate())
                && java.util.Objects.equals(snapshot.getPastStartDate(), latestWindow.getPastStartDate())
                && java.util.Objects.equals(snapshot.getPastEndDate(), latestWindow.getPastEndDate());
    }

    private WbSeoOpportunityEntity higherScoreSeo(WbSeoOpportunityEntity left, WbSeoOpportunityEntity right) {
        return Comparator.comparing(WbSeoOpportunityEntity::getScore).compare(left, right) >= 0 ? left : right;
    }

    private WbAdsIntelligenceEntity higherScoreAds(WbAdsIntelligenceEntity left, WbAdsIntelligenceEntity right) {
        return Comparator.comparing(WbAdsIntelligenceEntity::getScore).compare(left, right) >= 0 ? left : right;
    }

    private WbSeasonalOpportunityEntity higherScoreSeasonal(WbSeasonalOpportunityEntity left, WbSeasonalOpportunityEntity right) {
        return Comparator.comparing(WbSeasonalOpportunityEntity::getScore).compare(left, right) >= 0 ? left : right;
    }

    private Sort sortFor(SkuProblemSort sort) {
        return switch (sort) {
            case UPDATED_DESC -> Sort.by(Sort.Order.desc("updatedAt"), Sort.Order.desc("score"));
            case SCORE_DESC -> Sort.by(Sort.Order.desc("score"), Sort.Order.desc("updatedAt"));
        };
    }

    private String keyOf(WbSkuProblemEntity entity) {
        return keyOf(entity.getShop().getShopId(), entity.getNmId(), entity.getProblemType());
    }

    private String keyOf(Long shopId, Long nmId, SkuProblemType problemType) {
        return shopId + "|" + nmId + "|" + problemType.name();
    }

    private SkuProblemSeverity severityFor(int score) {
        if (score >= 85) {
            return SkuProblemSeverity.CRITICAL;
        }
        if (score >= 65) {
            return SkuProblemSeverity.HIGH;
        }
        if (score >= 45) {
            return SkuProblemSeverity.MEDIUM;
        }
        return SkuProblemSeverity.LOW;
    }

    private Map<String, Object> extendSignals(Map<String, Object> base, String key, Object value) {
        Map<String, Object> signals = new LinkedHashMap<>();
        if (base != null) {
            signals.putAll(base);
        }
        signals.put(key, value);
        return signals;
    }

    private long safeLong(Long value) {
        return value == null ? 0 : value;
    }

    private int safeInt(Integer value) {
        return value == null ? 0 : value;
    }

    private int clamp(int score) {
        return Math.max(0, Math.min(score, 100));
    }

    private String formatTimestamp(OffsetDateTime value) {
        return value == null ? null : value.toString();
    }

    private String formatDate(LocalDate value) {
        return value == null ? null : value.toString();
    }
}
