package com.tuandev.wb_agent_be.service;

import com.tuandev.wb_agent_be.domain.dto.dashboard.DashboardSummaryResponse;
import com.tuandev.wb_agent_be.domain.dto.sync.SyncOverviewResponse;
import com.tuandev.wb_agent_be.domain.entity.RecommendationStatus;
import com.tuandev.wb_agent_be.domain.entity.SkuProblemSeverity;
import com.tuandev.wb_agent_be.domain.entity.SkuProblemStatus;
import com.tuandev.wb_agent_be.domain.entity.SkuProblemType;
import com.tuandev.wb_agent_be.domain.entity.WbAnalyticsProductSnapshotEntity;
import com.tuandev.wb_agent_be.domain.entity.WbShopEntity;
import com.tuandev.wb_agent_be.domain.repository.WbAnalyticsProductHistoryRepository;
import com.tuandev.wb_agent_be.domain.repository.WbAnalyticsProductSnapshotRepository;
import com.tuandev.wb_agent_be.domain.repository.WbCardRepository;
import com.tuandev.wb_agent_be.domain.repository.WbRecommendationRepository;
import com.tuandev.wb_agent_be.domain.repository.WbSkuProblemRepository;
import com.tuandev.wb_agent_be.domain.repository.WbStockLevelRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import java.time.OffsetDateTime;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class DashboardSummaryService {

    public static final int LOW_STOCK_THRESHOLD = 5;
    public static final int TOP_RECOMMENDATION_LIMIT = 5;
    private static final String CARDS_SYNC = "cards";
    private static final String INVENTORY_SYNC = "stocks";
    private static final String ANALYTICS_SYNC = "analytics";

    private final ShopService shopService;
    private final WbCardRepository cardRepository;
    private final WbStockLevelRepository stockLevelRepository;
    private final WbAnalyticsProductSnapshotRepository snapshotRepository;
    private final WbAnalyticsProductHistoryRepository historyRepository;
    private final WbRecommendationRepository recommendationRepository;
    private final WbSkuProblemRepository skuProblemRepository;
    private final ShopSyncStateService shopSyncStateService;
    private final ControlPlaneService controlPlaneService;

    public DashboardSummaryResponse getSummary(Long userId, Long shopId) {
        WbShopEntity shop = shopService.getOwnedShopOrThrow(userId, shopId);
        int lowStockThreshold = controlPlaneService.inventoryLowStockThreshold(LOW_STOCK_THRESHOLD);

        WbCardRepository.CardSummaryProjection cardSummary = cardRepository.summarizeByShopId(shopId);
        WbStockLevelRepository.InventorySummaryProjection inventorySummary =
                stockLevelRepository.summarizeInventoryByShopId(shopId, lowStockThreshold);

        Optional<WbAnalyticsProductSnapshotEntity> latestSnapshot = snapshotRepository.findTopByShop_ShopIdOrderBySelectedEndDateDescIdDesc(shopId);
        DashboardSummaryResponse.AnalyticsSection analyticsSection = buildAnalyticsSection(shopId, latestSnapshot);

        long openTotal = recommendationRepository.countByShop_ShopIdAndStatus(shopId, RecommendationStatus.OPEN);
        Map<String, Long> openByPriority = initializePriorityCounts();
        recommendationRepository.summarizeOpenByPriority(shopId, RecommendationStatus.OPEN)
                .forEach(result -> openByPriority.put(result.getPriority().name(), result.getTotal()));

        Map<String, Long> openByIntent = initializeIntentCounts();
        recommendationRepository.summarizeOpenByIntent(shopId, RecommendationStatus.OPEN)
                .forEach(result -> openByIntent.put(result.getIntent().name(), result.getTotal()));

        List<DashboardSummaryResponse.HighlightSection> highlights = recommendationRepository
                .findTopHighlightsByShopIdAndStatus(shopId, RecommendationStatus.OPEN, PageRequest.of(0, TOP_RECOMMENDATION_LIMIT))
                .stream()
                .map(highlight -> new DashboardSummaryResponse.HighlightSection(
                        highlight.getId(),
                        highlight.getIntent(),
                        highlight.getPriority(),
                        highlight.getRiskLevel(),
                        highlight.getTitle(),
                        highlight.getSummary(),
                        highlight.getReason(),
                        highlight.getSuggestedAction(),
                        formatTimestamp(highlight.getCreatedAt())
                ))
                .toList();

        long openProblemTotal = skuProblemRepository.countByShop_ShopIdAndStatus(shopId, SkuProblemStatus.OPEN);
        long criticalProblemCount = countOpenProblemsBySeverity(shopId, SkuProblemSeverity.CRITICAL);
        long highProblemCount = countOpenProblemsBySeverity(shopId, SkuProblemSeverity.HIGH);
        long lowConversionCount = skuProblemRepository.findFilteredByShopId(
                shopId,
                SkuProblemType.LOW_CONVERSION,
                null,
                SkuProblemStatus.OPEN,
                null,
                PageRequest.of(0, 1)
        ).getTotalElements();
        long stockRiskCount = skuProblemRepository.findFilteredByShopId(
                shopId,
                SkuProblemType.OUT_OF_STOCK_RISK,
                null,
                SkuProblemStatus.OPEN,
                null,
                PageRequest.of(0, 1)
        ).getTotalElements();
        List<DashboardSummaryResponse.TopCriticalSkuProblemSection> topCriticalSkuProblems = skuProblemRepository
                .findTop5ByShop_ShopIdAndStatusOrderByScoreDescUpdatedAtDesc(shopId, SkuProblemStatus.OPEN)
                .stream()
                .filter(problem -> problem.getSeverity() == SkuProblemSeverity.CRITICAL)
                .limit(3)
                .map(problem -> new DashboardSummaryResponse.TopCriticalSkuProblemSection(
                        problem.getId(),
                        problem.getNmId(),
                        problem.getCard() == null ? null : problem.getCard().getId(),
                        problem.getCard() == null ? "Unknown product" : problem.getCard().getTitle(),
                        problem.getProblemType(),
                        problem.getSeverity(),
                        problem.getScore(),
                        problem.getReason(),
                        problem.getSuggestedAction(),
                        formatTimestamp(problem.getUpdatedAt())
                ))
                .toList();

        long totalCards = cardSummary == null ? 0 : cardSummary.getTotalCards();
        long activeCards = cardSummary == null ? 0 : cardSummary.getActiveCards();

        SyncOverviewResponse syncOverview = shopSyncStateService.buildOverview(shopId);

        return new DashboardSummaryResponse(
                new DashboardSummaryResponse.ShopSection(shop.getShopId(), shop.getName()),
                new DashboardSummaryResponse.ProductSection(
                        totalCards,
                        activeCards,
                        Math.max(totalCards - activeCards, 0)
                ),
                new DashboardSummaryResponse.InventorySection(
                        inventorySummary == null ? 0 : inventorySummary.getTotalTrackedSizes(),
                        inventorySummary == null ? 0 : inventorySummary.getTotalUnits(),
                        inventorySummary == null ? 0 : inventorySummary.getZeroStockCount(),
                        inventorySummary == null ? 0 : inventorySummary.getLowStockCount(),
                        lowStockThreshold
                ),
                analyticsSection,
                new DashboardSummaryResponse.RecommendationSection(openTotal, openByPriority, openByIntent),
                new DashboardSummaryResponse.ProblemPressureSection(
                        openProblemTotal,
                        criticalProblemCount,
                        highProblemCount,
                        lowConversionCount,
                        stockRiskCount
                ),
                new DashboardSummaryResponse.SyncStatusSection(
                        buildSyncDetail(syncOverview.cards()),
                        buildSyncDetail(syncOverview.inventory()),
                        buildSyncDetail(syncOverview.analytics())
                ),
                highlights,
                topCriticalSkuProblems
        );
    }

    private long countOpenProblemsBySeverity(Long shopId, SkuProblemSeverity severity) {
        return skuProblemRepository.countBySeverity(shopId, SkuProblemStatus.OPEN).stream()
                .filter(result -> result.getSeverity() == severity)
                .mapToLong(WbSkuProblemRepository.CountBySeverityProjection::getTotal)
                .sum();
    }

    private DashboardSummaryResponse.AnalyticsSection buildAnalyticsSection(Long shopId,
                                                                            Optional<WbAnalyticsProductSnapshotEntity> latestSnapshot) {
        if (latestSnapshot.isEmpty()) {
            return new DashboardSummaryResponse.AnalyticsSection(0, 0, null, null, null);
        }

        WbAnalyticsProductSnapshotEntity snapshot = latestSnapshot.get();
        long snapshotProductCount = snapshotRepository.countByShop_ShopIdAndSelectedStartDateAndSelectedEndDate(
                shopId,
                snapshot.getSelectedStartDate(),
                snapshot.getSelectedEndDate()
        );
        long historyProductCount = historyRepository.countDistinctNmIdByShopIdAndBucketDateBetween(
                shopId,
                snapshot.getSelectedStartDate(),
                snapshot.getSelectedEndDate()
        );

        return new DashboardSummaryResponse.AnalyticsSection(
                snapshotProductCount,
                historyProductCount,
                snapshot.getSelectedStartDate() == null ? null : snapshot.getSelectedStartDate().toString(),
                snapshot.getSelectedEndDate() == null ? null : snapshot.getSelectedEndDate().toString(),
                snapshot.getCurrency()
        );
    }

    private DashboardSummaryResponse.SyncDetailSection buildSyncDetail(SyncOverviewResponse.SyncDetail detail) {
        return new DashboardSummaryResponse.SyncDetailSection(
                detail.status(),
                detail.lastSuccessfulSyncAt(),
                detail.lastAttemptAt(),
                detail.nextScheduledAt(),
                detail.staleAfterAt(),
                detail.failureCount(),
                detail.stale(),
                detail.neverSynced(),
                detail.syncing()
        );
    }

    private Map<String, Long> initializePriorityCounts() {
        Map<String, Long> counts = new LinkedHashMap<>();
        Arrays.stream(com.tuandev.wb_agent_be.domain.entity.RecommendationPriority.values())
                .forEach(priority -> counts.put(priority.name(), 0L));
        return counts;
    }

    private Map<String, Long> initializeIntentCounts() {
        Map<String, Long> counts = new LinkedHashMap<>();
        Arrays.stream(com.tuandev.wb_agent_be.domain.entity.AiAnalysisIntent.values())
                .forEach(intent -> counts.put(intent.name(), 0L));
        return counts;
    }

    private String formatTimestamp(OffsetDateTime value) {
        return value == null ? null : value.toString();
    }
}
