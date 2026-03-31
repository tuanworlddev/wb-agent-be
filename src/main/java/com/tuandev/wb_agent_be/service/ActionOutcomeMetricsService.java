package com.tuandev.wb_agent_be.service;

import com.tuandev.wb_agent_be.domain.dto.inventory.InventoryRiskResponse;
import com.tuandev.wb_agent_be.domain.dto.inventory.InventoryRiskSort;
import com.tuandev.wb_agent_be.domain.dto.sync.SyncOverviewResponse;
import com.tuandev.wb_agent_be.domain.entity.ActionType;
import com.tuandev.wb_agent_be.domain.entity.RecommendationPriority;
import com.tuandev.wb_agent_be.domain.entity.RecommendationStatus;
import com.tuandev.wb_agent_be.domain.entity.WbActionPlanEntity;
import com.tuandev.wb_agent_be.domain.entity.WbAnalyticsProductSnapshotEntity;
import com.tuandev.wb_agent_be.domain.entity.WbCardEntity;
import com.tuandev.wb_agent_be.domain.entity.WbRecommendationEntity;
import com.tuandev.wb_agent_be.domain.entity.WbShopEntity;
import com.tuandev.wb_agent_be.domain.repository.WbAiAnalysisRequestRepository;
import com.tuandev.wb_agent_be.domain.repository.WbAnalyticsProductSnapshotRepository;
import com.tuandev.wb_agent_be.domain.repository.WbCardRepository;
import com.tuandev.wb_agent_be.domain.repository.WbRecommendationRepository;
import com.tuandev.wb_agent_be.domain.repository.WbStockLevelRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class ActionOutcomeMetricsService {

    private final WbStockLevelRepository stockLevelRepository;
    private final WbAnalyticsProductSnapshotRepository analyticsSnapshotRepository;
    private final WbRecommendationRepository recommendationRepository;
    private final WbAiAnalysisRequestRepository analysisRequestRepository;
    private final InventoryRiskService inventoryRiskService;
    private final ShopSyncStateService shopSyncStateService;
    private final WbCardRepository cardRepository;

    MeasurementSnapshot capture(WbActionPlanEntity actionPlan) {
        WbShopEntity shop = actionPlan.getShop();
        Map<String, Object> metrics = new LinkedHashMap<>();

        metrics.put("inventory", captureInventoryMetrics(shop));
        metrics.put("analytics", captureAnalyticsMetrics(shop));
        metrics.put("recommendations", captureRecommendationMetrics(shop, actionPlan));
        metrics.put("sync", captureSyncMetrics(shop));
        metrics.put("analysis", captureAnalysisMetrics(shop));

        Map<String, Object> target = captureTargetMetrics(actionPlan);
        if (!target.isEmpty()) {
            metrics.put("target", target);
        }

        return new MeasurementSnapshot(deriveNmId(actionPlan).orElse(null), metrics, OffsetDateTime.now());
    }

    private Map<String, Object> captureInventoryMetrics(WbShopEntity shop) {
        Map<String, Object> inventory = new LinkedHashMap<>();
        WbStockLevelRepository.InventorySummaryProjection summary = stockLevelRepository
                .summarizeInventoryByShopId(shop.getShopId(), InventoryRiskService.LOW_STOCK_THRESHOLD);
        inventory.put("totalUnits", summary == null ? 0L : summary.getTotalUnits());
        inventory.put("zeroStockSizes", summary == null ? 0L : summary.getZeroStockCount());
        inventory.put("lowStockSizes", summary == null ? 0L : summary.getLowStockCount());

        List<InventoryRiskResponse> risks = inventoryRiskService
                .listRisksForShop(shop, null, true, InventoryRiskSort.SCORE_DESC, 0, 100)
                .items();
        inventory.put("inventoryRiskLevel", risks.isEmpty() ? null : risks.getFirst().riskLevel().name());
        inventory.put("inventoryRiskTypes", risks.stream()
                .map(risk -> risk.riskType().name())
                .distinct()
                .toList());
        return inventory;
    }

    private Map<String, Object> captureAnalyticsMetrics(WbShopEntity shop) {
        Map<String, Object> analytics = new LinkedHashMap<>();
        Optional<WbAnalyticsProductSnapshotEntity> latestSnapshot = analyticsSnapshotRepository
                .findTopByShop_ShopIdOrderBySelectedEndDateDescIdDesc(shop.getShopId());
        if (latestSnapshot.isEmpty()) {
            return analytics;
        }

        WbAnalyticsProductSnapshotEntity snapshot = latestSnapshot.orElseThrow();
        WbAnalyticsProductSnapshotRepository.AnalyticsWindowSummaryProjection summary =
                analyticsSnapshotRepository.summarizeSelectedWindowByShopId(
                        shop.getShopId(),
                        snapshot.getSelectedStartDate(),
                        snapshot.getSelectedEndDate()
                );

        analytics.put("selectedWindowStart", snapshot.getSelectedStartDate().toString());
        analytics.put("selectedWindowEnd", snapshot.getSelectedEndDate().toString());
        analytics.put("openCount", summary == null ? 0L : summary.getOpenCount());
        analytics.put("cartCount", summary == null ? 0L : summary.getCartCount());
        analytics.put("orderCount", summary == null ? 0L : summary.getOrderCount());
        analytics.put("buyoutCount", summary == null ? 0L : summary.getBuyoutCount());
        analytics.put("addToCartPercent", toInteger(summary == null ? null : summary.getAddToCartPercent()));
        analytics.put("cartToOrderPercent", toInteger(summary == null ? null : summary.getCartToOrderPercent()));
        analytics.put("buyoutPercent", toInteger(summary == null ? null : summary.getBuyoutPercent()));
        return analytics;
    }

    private Map<String, Object> captureRecommendationMetrics(WbShopEntity shop, WbActionPlanEntity actionPlan) {
        Map<String, Object> recommendations = new LinkedHashMap<>();
        recommendations.put("openCount", recommendationRepository.countByShop_ShopIdAndStatus(
                shop.getShopId(),
                RecommendationStatus.OPEN
        ));
        recommendations.put("criticalOpenCount", recommendationRepository.countByShop_ShopIdAndStatusAndPriority(
                shop.getShopId(),
                RecommendationStatus.OPEN,
                RecommendationPriority.CRITICAL
        ));

        if (actionPlan.getActionType() == ActionType.ACK_RECOMMENDATION && actionPlan.getTargetId() != null) {
            String targetStatus = recommendationRepository.findByIdAndShop_ShopId(actionPlan.getTargetId(), shop.getShopId())
                    .map(WbRecommendationEntity::getStatus)
                    .map(Enum::name)
                    .orElse(null);
            recommendations.put("targetStatus", targetStatus);
        }

        return recommendations;
    }

    private Map<String, Object> captureSyncMetrics(WbShopEntity shop) {
        Map<String, Object> sync = new LinkedHashMap<>();
        SyncOverviewResponse overview = shopSyncStateService.buildOverview(shop.getShopId());

        sync.put("cardsStatus", overview.cards() == null || overview.cards().status() == null ? null : overview.cards().status().name());
        sync.put("stocksStatus", overview.inventory() == null || overview.inventory().status() == null ? null : overview.inventory().status().name());
        sync.put("analyticsStatus", overview.analytics() == null || overview.analytics().status() == null ? null : overview.analytics().status().name());
        sync.put("cardsFresh", overview.cards() != null && !overview.cards().stale());
        sync.put("stocksFresh", overview.inventory() != null && !overview.inventory().stale());
        sync.put("analyticsFresh", overview.analytics() != null && !overview.analytics().stale());

        List<String> staleDomains = new ArrayList<>();
        if (overview.cards() == null || overview.cards().stale()) {
            staleDomains.add("cards");
        }
        if (overview.inventory() == null || overview.inventory().stale()) {
            staleDomains.add("stocks");
        }
        if (overview.analytics() == null || overview.analytics().stale()) {
            staleDomains.add("analytics");
        }
        sync.put("staleDomains", staleDomains);
        return sync;
    }

    private Map<String, Object> captureAnalysisMetrics(WbShopEntity shop) {
        Map<String, Object> analysis = new LinkedHashMap<>();
        analysis.put("completedAnalysisCount", analysisRequestRepository.countByShop_ShopIdAndStatusCompleted(shop.getShopId()));
        analysis.put("generatedRecommendationCount", recommendationRepository.countByShop_ShopId(shop.getShopId()));
        return analysis;
    }

    private Map<String, Object> captureTargetMetrics(WbActionPlanEntity actionPlan) {
        Map<String, Object> target = new LinkedHashMap<>();
        deriveNmId(actionPlan).ifPresent(nmId -> target.put("nmId", nmId));
        if (actionPlan.getTargetId() != null) {
            target.put("targetId", actionPlan.getTargetId());
        }
        target.put("targetType", actionPlan.getTargetType().name());
        return target;
    }

    Optional<Long> deriveNmId(WbActionPlanEntity actionPlan) {
        if (actionPlan.getActionType() != ActionType.PREPARE_LISTING_UPDATE
                && actionPlan.getActionType() != ActionType.PREPARE_ADS_STRATEGY) {
            return Optional.empty();
        }

        Object payloadNmId = actionPlan.getProposedPayload().get("nmId");
        if (payloadNmId instanceof Number number) {
            return Optional.of(number.longValue());
        }
        if (actionPlan.getTargetId() == null) {
            return Optional.empty();
        }

        return cardRepository.findByIdAndShop_ShopId(actionPlan.getTargetId(), actionPlan.getShop().getShopId())
                .map(WbCardEntity::getNmId);
    }

    private Integer toInteger(Number value) {
        return value == null ? null : value.intValue();
    }

    record MeasurementSnapshot(Long nmId, Map<String, Object> metrics, OffsetDateTime measuredAt) {
    }
}
