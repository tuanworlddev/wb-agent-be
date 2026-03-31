package com.tuandev.wb_agent_be.domain.dto.dashboard;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.tuandev.wb_agent_be.domain.entity.AiAnalysisIntent;
import com.tuandev.wb_agent_be.domain.entity.AiRiskLevel;
import com.tuandev.wb_agent_be.domain.entity.RecommendationPriority;
import com.tuandev.wb_agent_be.domain.entity.SkuProblemSeverity;
import com.tuandev.wb_agent_be.domain.entity.SkuProblemType;
import com.tuandev.wb_agent_be.domain.entity.SyncStatus;

import java.util.List;
import java.util.Map;

public record DashboardSummaryResponse(
        ShopSection shop,
        ProductSection products,
        InventorySection inventory,
        AnalyticsSection analytics,
        RecommendationSection recommendations,
        @JsonProperty("problem_pressure") ProblemPressureSection problemPressure,
        @JsonProperty("sync_status") SyncStatusSection syncStatus,
        List<HighlightSection> highlights,
        @JsonProperty("top_critical_sku_problems") List<TopCriticalSkuProblemSection> topCriticalSkuProblems
) {

    public record ShopSection(
            @JsonProperty("shopId") Long shopId,
            @JsonProperty("shopName") String shopName
    ) {
    }

    public record ProductSection(
            @JsonProperty("totalCards") long totalCards,
            @JsonProperty("activeCards") long activeCards,
            @JsonProperty("inactiveCards") long inactiveCards
    ) {
    }

    public record InventorySection(
            @JsonProperty("totalTrackedSizes") long totalTrackedSizes,
            @JsonProperty("totalUnits") long totalUnits,
            @JsonProperty("zeroStockCount") long zeroStockCount,
            @JsonProperty("lowStockCount") long lowStockCount,
            @JsonProperty("lowStockThresholdUsed") int lowStockThresholdUsed
    ) {
    }

    public record AnalyticsSection(
            @JsonProperty("snapshotProductCount") long snapshotProductCount,
            @JsonProperty("historyProductCount") long historyProductCount,
            @JsonProperty("latestWindowStart") String latestWindowStart,
            @JsonProperty("latestWindowEnd") String latestWindowEnd,
            @JsonProperty("latestCurrency") String latestCurrency
    ) {
    }

    public record RecommendationSection(
            @JsonProperty("openTotal") long openTotal,
            @JsonProperty("openByPriority") Map<String, Long> openByPriority,
            @JsonProperty("openByIntent") Map<String, Long> openByIntent
    ) {
    }

    public record ProblemPressureSection(
            @JsonProperty("openTotal") long openTotal,
            @JsonProperty("criticalCount") long criticalCount,
            @JsonProperty("highCount") long highCount,
            @JsonProperty("lowConversionCount") long lowConversionCount,
            @JsonProperty("stockRiskCount") long stockRiskCount
    ) {
    }

    public record SyncStatusSection(
            SyncDetailSection cards,
            SyncDetailSection inventory,
            SyncDetailSection analytics
    ) {
    }

    public record SyncDetailSection(
            SyncStatus status,
            @JsonProperty("lastSuccessfulSyncAt") String lastSuccessfulSyncAt,
            @JsonProperty("lastAttemptAt") String lastAttemptAt,
            @JsonProperty("nextScheduledAt") String nextScheduledAt,
            @JsonProperty("staleAfterAt") String staleAfterAt,
            @JsonProperty("failureCount") int failureCount,
            boolean stale,
            boolean neverSynced,
            boolean syncing
    ) {
    }

    public record HighlightSection(
            Long id,
            AiAnalysisIntent intent,
            RecommendationPriority priority,
            @JsonProperty("risk_level") AiRiskLevel riskLevel,
            String title,
            String summary,
            String reason,
            @JsonProperty("suggested_action") String suggestedAction,
            @JsonProperty("created_at") String createdAt
    ) {
    }

    public record TopCriticalSkuProblemSection(
            Long id,
            @JsonProperty("nm_id") Long nmId,
            @JsonProperty("card_id") Long cardId,
            @JsonProperty("product_title") String productTitle,
            @JsonProperty("problem_type") SkuProblemType problemType,
            SkuProblemSeverity severity,
            int score,
            String reason,
            @JsonProperty("suggested_action") String suggestedAction,
            @JsonProperty("updated_at") String updatedAt
    ) {
    }
}
