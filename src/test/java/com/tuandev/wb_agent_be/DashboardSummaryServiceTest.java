package com.tuandev.wb_agent_be;

import com.tuandev.wb_agent_be.domain.dto.dashboard.DashboardSummaryResponse;
import com.tuandev.wb_agent_be.domain.dto.sync.SyncOverviewResponse;
import com.tuandev.wb_agent_be.domain.entity.AiAnalysisIntent;
import com.tuandev.wb_agent_be.domain.entity.AiRiskLevel;
import com.tuandev.wb_agent_be.domain.entity.RecommendationPriority;
import com.tuandev.wb_agent_be.domain.entity.RecommendationStatus;
import com.tuandev.wb_agent_be.domain.entity.ShopStatus;
import com.tuandev.wb_agent_be.domain.entity.SkuProblemSeverity;
import com.tuandev.wb_agent_be.domain.entity.SkuProblemStatus;
import com.tuandev.wb_agent_be.domain.entity.SkuProblemType;
import com.tuandev.wb_agent_be.domain.entity.SyncStatus;
import com.tuandev.wb_agent_be.domain.entity.WbAnalyticsProductSnapshotEntity;
import com.tuandev.wb_agent_be.domain.entity.WbCardEntity;
import com.tuandev.wb_agent_be.domain.entity.WbShopEntity;
import com.tuandev.wb_agent_be.domain.repository.WbAnalyticsProductHistoryRepository;
import com.tuandev.wb_agent_be.domain.repository.WbAnalyticsProductSnapshotRepository;
import com.tuandev.wb_agent_be.domain.repository.WbCardRepository;
import com.tuandev.wb_agent_be.domain.repository.WbRecommendationRepository;
import com.tuandev.wb_agent_be.domain.repository.WbSkuProblemRepository;
import com.tuandev.wb_agent_be.domain.repository.WbStockLevelRepository;
import com.tuandev.wb_agent_be.service.DashboardSummaryService;
import com.tuandev.wb_agent_be.service.ControlPlaneService;
import com.tuandev.wb_agent_be.service.ShopService;
import com.tuandev.wb_agent_be.service.ShopSyncStateService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DashboardSummaryServiceTest {

    @Mock
    private ShopService shopService;

    @Mock
    private WbCardRepository cardRepository;

    @Mock
    private WbStockLevelRepository stockLevelRepository;

    @Mock
    private WbAnalyticsProductSnapshotRepository snapshotRepository;

    @Mock
    private WbAnalyticsProductHistoryRepository historyRepository;

    @Mock
    private WbRecommendationRepository recommendationRepository;
    @Mock
    private WbSkuProblemRepository skuProblemRepository;

    @Mock
    private ShopSyncStateService shopSyncStateService;
    @Mock
    private ControlPlaneService controlPlaneService;

    private DashboardSummaryService dashboardSummaryService;

    @BeforeEach
    void setUp() {
        dashboardSummaryService = new DashboardSummaryService(
                shopService,
                cardRepository,
                stockLevelRepository,
                snapshotRepository,
                historyRepository,
                recommendationRepository,
                skuProblemRepository,
                shopSyncStateService,
                controlPlaneService
        );
        when(controlPlaneService.inventoryLowStockThreshold(DashboardSummaryService.LOW_STOCK_THRESHOLD))
                .thenReturn(DashboardSummaryService.LOW_STOCK_THRESHOLD);
    }

    @Test
    void getSummary_mapsAggregatesAndDefaultsMissingSections() {
        WbShopEntity shop = WbShopEntity.builder()
                .shopId(50L)
                .name("Dashboard Shop")
                .status(ShopStatus.ACTIVE)
                .build();

        when(shopService.getOwnedShopOrThrow(7L, 50L)).thenReturn(shop);
        when(cardRepository.summarizeByShopId(50L)).thenReturn(new WbCardRepository.CardSummaryProjection() {
            @Override
            public long getTotalCards() {
                return 4;
            }

            @Override
            public long getActiveCards() {
                return 3;
            }
        });
        when(stockLevelRepository.summarizeInventoryByShopId(50L, DashboardSummaryService.LOW_STOCK_THRESHOLD))
                .thenReturn(new WbStockLevelRepository.InventorySummaryProjection() {
                    @Override
                    public long getTotalTrackedSizes() {
                        return 6;
                    }

                    @Override
                    public long getTotalUnits() {
                        return 18;
                    }

                    @Override
                    public long getZeroStockCount() {
                        return 2;
                    }

                    @Override
                    public long getLowStockCount() {
                        return 1;
                    }
                });

        WbAnalyticsProductSnapshotEntity latestSnapshot = new WbAnalyticsProductSnapshotEntity();
        latestSnapshot.setSelectedStartDate(LocalDate.of(2026, 3, 1));
        latestSnapshot.setSelectedEndDate(LocalDate.of(2026, 3, 28));
        latestSnapshot.setCurrency("RUB");
        when(snapshotRepository.findTopByShop_ShopIdOrderBySelectedEndDateDescIdDesc(50L)).thenReturn(Optional.of(latestSnapshot));
        when(snapshotRepository.countByShop_ShopIdAndSelectedStartDateAndSelectedEndDate(50L, LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 28)))
                .thenReturn(3L);
        when(historyRepository.countDistinctNmIdByShopIdAndBucketDateBetween(50L, LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 28)))
                .thenReturn(2L);

        when(recommendationRepository.countByShop_ShopIdAndStatus(50L, RecommendationStatus.OPEN)).thenReturn(2L);
        when(recommendationRepository.summarizeOpenByPriority(50L, RecommendationStatus.OPEN)).thenReturn(List.of(
                priorityCount(RecommendationPriority.CRITICAL, 1),
                priorityCount(RecommendationPriority.HIGH, 1)
        ));
        when(recommendationRepository.summarizeOpenByIntent(50L, RecommendationStatus.OPEN)).thenReturn(List.of(
                intentCount(AiAnalysisIntent.INVENTORY_HEALTH, 1),
                intentCount(AiAnalysisIntent.AD_CANDIDATES, 1)
        ));
        when(recommendationRepository.findTopHighlightsByShopIdAndStatus(org.mockito.ArgumentMatchers.eq(50L), org.mockito.ArgumentMatchers.eq(RecommendationStatus.OPEN), org.mockito.ArgumentMatchers.any()))
                .thenReturn(List.of(highlight(10L, RecommendationPriority.CRITICAL, "Restock now")));
        when(skuProblemRepository.countByShop_ShopIdAndStatus(50L, SkuProblemStatus.OPEN)).thenReturn(3L);
        when(skuProblemRepository.countBySeverity(50L, SkuProblemStatus.OPEN)).thenReturn(List.of(
                severityCount(SkuProblemSeverity.CRITICAL, 1),
                severityCount(SkuProblemSeverity.HIGH, 2)
        ));
        when(skuProblemRepository.findFilteredByShopId(
                org.mockito.ArgumentMatchers.eq(50L),
                org.mockito.ArgumentMatchers.eq(SkuProblemType.LOW_CONVERSION),
                org.mockito.ArgumentMatchers.isNull(),
                org.mockito.ArgumentMatchers.eq(SkuProblemStatus.OPEN),
                org.mockito.ArgumentMatchers.isNull(),
                org.mockito.ArgumentMatchers.any()
        )).thenReturn(new org.springframework.data.domain.PageImpl<>(List.of(), org.springframework.data.domain.PageRequest.of(0, 1), 1));
        when(skuProblemRepository.findFilteredByShopId(
                org.mockito.ArgumentMatchers.eq(50L),
                org.mockito.ArgumentMatchers.eq(SkuProblemType.OUT_OF_STOCK_RISK),
                org.mockito.ArgumentMatchers.isNull(),
                org.mockito.ArgumentMatchers.eq(SkuProblemStatus.OPEN),
                org.mockito.ArgumentMatchers.isNull(),
                org.mockito.ArgumentMatchers.any()
        )).thenReturn(new org.springframework.data.domain.PageImpl<>(List.of(), org.springframework.data.domain.PageRequest.of(0, 1), 2));
        when(skuProblemRepository.findTop5ByShop_ShopIdAndStatusOrderByScoreDescUpdatedAtDesc(50L, SkuProblemStatus.OPEN))
                .thenReturn(List.of(topProblem(shop, 7001L, "Critical coat", SkuProblemType.OUT_OF_STOCK_RISK, 91)));

        when(shopSyncStateService.buildOverview(50L)).thenReturn(new SyncOverviewResponse(
                50L,
                true,
                "Initial sync complete",
                new SyncOverviewResponse.SyncDetail(
                        "cards",
                        SyncStatus.COMPLETED,
                        "2026-03-29T08:00Z",
                        "2026-03-29T08:05Z",
                        "2026-03-29T08:30Z",
                        "2026-03-29T08:30Z",
                        0,
                        false,
                        false,
                        false
                ),
                new SyncOverviewResponse.SyncDetail(
                        "stocks",
                        SyncStatus.FAILED,
                        null,
                        "2026-03-29T09:00Z",
                        "2026-03-29T09:10Z",
                        null,
                        1,
                        true,
                        true,
                        false
                ),
                new SyncOverviewResponse.SyncDetail(
                        "analytics",
                        null,
                        null,
                        null,
                        null,
                        null,
                        0,
                        true,
                        true,
                        false
                )
        ));

        DashboardSummaryResponse response = dashboardSummaryService.getSummary(7L, 50L);

        assertEquals(50L, response.shop().shopId());
        assertEquals("Dashboard Shop", response.shop().shopName());
        assertEquals(4, response.products().totalCards());
        assertEquals(3, response.products().activeCards());
        assertEquals(1, response.products().inactiveCards());
        assertEquals(6, response.inventory().totalTrackedSizes());
        assertEquals(18, response.inventory().totalUnits());
        assertEquals(2, response.inventory().zeroStockCount());
        assertEquals(1, response.inventory().lowStockCount());
        assertEquals(DashboardSummaryService.LOW_STOCK_THRESHOLD, response.inventory().lowStockThresholdUsed());
        assertEquals(3, response.analytics().snapshotProductCount());
        assertEquals(2, response.analytics().historyProductCount());
        assertEquals("2026-03-01", response.analytics().latestWindowStart());
        assertEquals("2026-03-28", response.analytics().latestWindowEnd());
        assertEquals("RUB", response.analytics().latestCurrency());
        assertEquals(2, response.recommendations().openTotal());
        assertEquals(1L, response.recommendations().openByPriority().get("CRITICAL"));
        assertEquals(0L, response.recommendations().openByPriority().get("LOW"));
        assertEquals(1L, response.recommendations().openByIntent().get("INVENTORY_HEALTH"));
        assertEquals(3, response.problemPressure().openTotal());
        assertEquals(1, response.problemPressure().criticalCount());
        assertEquals(2, response.problemPressure().highCount());
        assertEquals(1, response.problemPressure().lowConversionCount());
        assertEquals(2, response.problemPressure().stockRiskCount());
        assertEquals(SyncStatus.COMPLETED, response.syncStatus().cards().status());
        assertEquals("2026-03-29T08:00Z", response.syncStatus().cards().lastSuccessfulSyncAt());
        assertEquals("2026-03-29T08:05Z", response.syncStatus().cards().lastAttemptAt());
        assertEquals(SyncStatus.FAILED, response.syncStatus().inventory().status());
        assertNull(response.syncStatus().inventory().lastSuccessfulSyncAt());
        assertEquals(1, response.syncStatus().inventory().failureCount());
        assertEquals(true, response.syncStatus().inventory().neverSynced());
        assertNull(response.syncStatus().analytics().status());
        assertEquals(1, response.highlights().size());
        assertEquals("Restock now", response.highlights().getFirst().title());
        assertEquals(1, response.topCriticalSkuProblems().size());
        assertEquals("Critical coat", response.topCriticalSkuProblems().getFirst().productTitle());
    }

    private WbSkuProblemRepository.CountBySeverityProjection severityCount(SkuProblemSeverity severity, long total) {
        return new WbSkuProblemRepository.CountBySeverityProjection() {
            @Override
            public SkuProblemSeverity getSeverity() {
                return severity;
            }

            @Override
            public long getTotal() {
                return total;
            }
        };
    }

    private WbRecommendationRepository.RecommendationPriorityCountProjection priorityCount(RecommendationPriority priority, long total) {
        return new WbRecommendationRepository.RecommendationPriorityCountProjection() {
            @Override
            public RecommendationPriority getPriority() {
                return priority;
            }

            @Override
            public long getTotal() {
                return total;
            }
        };
    }

    private WbRecommendationRepository.RecommendationIntentCountProjection intentCount(AiAnalysisIntent intent, long total) {
        return new WbRecommendationRepository.RecommendationIntentCountProjection() {
            @Override
            public AiAnalysisIntent getIntent() {
                return intent;
            }

            @Override
            public long getTotal() {
                return total;
            }
        };
    }

    private WbRecommendationRepository.RecommendationHighlightProjection highlight(Long id,
                                                                                   RecommendationPriority priority,
                                                                                   String title) {
        return new WbRecommendationRepository.RecommendationHighlightProjection() {
            @Override
            public Long getId() {
                return id;
            }

            @Override
            public AiAnalysisIntent getIntent() {
                return AiAnalysisIntent.INVENTORY_HEALTH;
            }

            @Override
            public RecommendationPriority getPriority() {
                return priority;
            }

            @Override
            public AiRiskLevel getRiskLevel() {
                return AiRiskLevel.HIGH;
            }

            @Override
            public String getTitle() {
                return title;
            }

            @Override
            public String getSummary() {
                return "summary";
            }

            @Override
            public String getReason() {
                return "reason";
            }

            @Override
            public String getSuggestedAction() {
                return "action";
            }

            @Override
            public OffsetDateTime getCreatedAt() {
                return OffsetDateTime.parse("2026-03-29T08:10:00Z");
            }
        };
    }

    private com.tuandev.wb_agent_be.domain.entity.WbSkuProblemEntity topProblem(WbShopEntity shop,
                                                                                 Long nmId,
                                                                                 String title,
                                                                                 SkuProblemType type,
                                                                                 int score) {
        WbCardEntity card = new WbCardEntity();
        card.setShop(shop);
        card.setNmId(nmId);
        card.setTitle(title);
        card.setIsActive(true);

        com.tuandev.wb_agent_be.domain.entity.WbSkuProblemEntity problem = new com.tuandev.wb_agent_be.domain.entity.WbSkuProblemEntity();
        problem.setId(301L);
        problem.setShop(shop);
        problem.setCard(card);
        problem.setNmId(nmId);
        problem.setProblemType(type);
        problem.setSeverity(SkuProblemSeverity.CRITICAL);
        problem.setScore(score);
        problem.setReason("Critical product problem");
        problem.setSuggestedAction("REFRESH_SYNC");
        problem.setStatus(SkuProblemStatus.OPEN);
        problem.setUpdatedAt(OffsetDateTime.parse("2026-03-29T10:00:00Z"));
        return problem;
    }
}
