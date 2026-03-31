package com.tuandev.wb_agent_be.service;

import com.tuandev.wb_agent_be.domain.entity.AdsReadinessLevel;
import com.tuandev.wb_agent_be.domain.entity.SeasonalOpportunityType;
import com.tuandev.wb_agent_be.domain.entity.SeasonalTrendDirection;
import com.tuandev.wb_agent_be.domain.entity.ShopStatus;
import com.tuandev.wb_agent_be.domain.entity.SkuProblemStatus;
import com.tuandev.wb_agent_be.domain.entity.SkuProblemType;
import com.tuandev.wb_agent_be.domain.entity.WbAdsIntelligenceEntity;
import com.tuandev.wb_agent_be.domain.entity.WbAnalyticsProductSnapshotEntity;
import com.tuandev.wb_agent_be.domain.entity.WbCardEntity;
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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SkuProblemDetectionServiceTest {

    @Mock private ShopService shopService;
    @Mock private WbSkuProblemRepository skuProblemRepository;
    @Mock private WbCardRepository cardRepository;
    @Mock private WbStockLevelRepository stockLevelRepository;
    @Mock private WbAnalyticsProductSnapshotRepository snapshotRepository;
    @Mock private WbSeoOpportunityRepository seoOpportunityRepository;
    @Mock private WbAdsIntelligenceRepository adsIntelligenceRepository;
    @Mock private WbSeasonalOpportunityRepository seasonalOpportunityRepository;
    @Mock private WbRecommendationRepository recommendationRepository;
    @Mock private InventoryRiskService inventoryRiskService;
    @Mock private SkuProblemRecommendationBridgeService skuProblemRecommendationBridgeService;

    private SkuProblemDetectionService service;
    private WbShopEntity shop;
    private WbCardEntity card;

    @BeforeEach
    void setUp() {
        service = new SkuProblemDetectionService(
                shopService,
                skuProblemRepository,
                cardRepository,
                stockLevelRepository,
                snapshotRepository,
                seoOpportunityRepository,
                adsIntelligenceRepository,
                seasonalOpportunityRepository,
                recommendationRepository,
                inventoryRiskService,
                skuProblemRecommendationBridgeService
        );

        shop = WbShopEntity.builder()
                .shopId(77L)
                .name("Problem Shop")
                .status(ShopStatus.ACTIVE)
                .build();
        card = new WbCardEntity();
        card.setId(501L);
        card.setShop(shop);
        card.setNmId(900001L);
        card.setImtId(800001L);
        card.setTitle("Signal Coat");
        card.setBrand("North");
        card.setSubjectName("Coat");
        card.setIsActive(true);

        when(inventoryRiskService.lowStockThreshold()).thenReturn(5);
        when(cardRepository.findAllByShop_ShopIdOrderByNmIdAsc(77L)).thenReturn(List.of(card));
        when(skuProblemRepository.findAllByShop_ShopId(77L)).thenReturn(List.of());
        when(seoOpportunityRepository.findAllByShop_ShopId(77L)).thenReturn(List.of());
        when(adsIntelligenceRepository.findAllByShop_ShopId(77L)).thenReturn(List.of());
        when(seasonalOpportunityRepository.findAllByShop_ShopId(77L)).thenReturn(List.of());
        when(snapshotRepository.findTopByShop_ShopIdOrderBySelectedEndDateDescIdDesc(77L)).thenReturn(Optional.empty());
        when(stockLevelRepository.findInventoryRiskSignalsByShopId(77L, 5)).thenReturn(List.of());
        when(skuProblemRepository.saveAll(any())).thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void recompute_detectsOutOfStockRisk() {
        when(stockLevelRepository.findInventoryRiskSignalsByShopId(77L, 5)).thenReturn(List.of(inventory(1L, 2L, 1L, 1L)));
        when(snapshotRepository.findTopByShop_ShopIdOrderBySelectedEndDateDescIdDesc(77L)).thenReturn(Optional.of(snapshot(80L, 3L, 4, 20)));
        when(snapshotRepository.findAllByShop_ShopIdOrderByNmIdAsc(77L)).thenReturn(List.of(snapshot(80L, 3L, 4, 20)));

        service.recomputeForShop(shop);

        assertSavedProblem(SkuProblemType.OUT_OF_STOCK_RISK, "REFRESH_SYNC");
    }

    @Test
    void recompute_detectsHighStockLowSales() {
        when(stockLevelRepository.findInventoryRiskSignalsByShopId(77L, 5)).thenReturn(List.of(inventory(24L, 2L, 0L, 0L)));
        when(snapshotRepository.findTopByShop_ShopIdOrderBySelectedEndDateDescIdDesc(77L)).thenReturn(Optional.of(snapshot(40L, 1L, 12, 9)));
        when(snapshotRepository.findAllByShop_ShopIdOrderByNmIdAsc(77L)).thenReturn(List.of(snapshot(40L, 1L, 12, 9)));

        service.recomputeForShop(shop);

        assertSavedProblem(SkuProblemType.HIGH_STOCK_LOW_SALES, "RUN_AI_ANALYSIS");
    }

    @Test
    void recompute_detectsLowConversion() {
        when(snapshotRepository.findTopByShop_ShopIdOrderBySelectedEndDateDescIdDesc(77L)).thenReturn(Optional.of(snapshot(120L, 1L, 3, 8)));
        when(snapshotRepository.findAllByShop_ShopIdOrderByNmIdAsc(77L)).thenReturn(List.of(snapshot(120L, 1L, 3, 8)));

        service.recomputeForShop(shop);

        assertSavedProblem(SkuProblemType.LOW_CONVERSION, "RUN_AI_ANALYSIS");
    }

    @Test
    void recompute_detectsSeoWeak() {
        when(seoOpportunityRepository.findAllByShop_ShopId(77L)).thenReturn(List.of(seo(82)));

        service.recomputeForShop(shop);

        assertSavedProblem(SkuProblemType.SEO_WEAK, "PREPARE_LISTING_UPDATE");
    }

    @Test
    void recompute_detectsAdsBlockedByReadiness() {
        when(adsIntelligenceRepository.findAllByShop_ShopId(77L)).thenReturn(List.of(ads(AdsReadinessLevel.BLOCKED, 71)));

        service.recomputeForShop(shop);

        assertSavedProblem(SkuProblemType.ADS_BLOCKED_BY_READINESS, "PREPARE_ADS_STRATEGY");
    }

    @Test
    void recompute_detectsSeasonalMomentumDrop() {
        when(seasonalOpportunityRepository.findAllByShop_ShopId(77L)).thenReturn(List.of(seasonal(SeasonalTrendDirection.FALLING, 73)));

        service.recomputeForShop(shop);

        assertSavedProblem(SkuProblemType.SEASONAL_MOMENTUM_DROP, "RUN_AI_ANALYSIS");
    }

    @Test
    void recompute_resolvesStaleProblemsThatNoLongerExist() {
        WbSkuProblemEntity existing = new WbSkuProblemEntity();
        existing.setId(901L);
        existing.setShop(shop);
        existing.setCard(card);
        existing.setNmId(card.getNmId());
        existing.setProblemType(SkuProblemType.SEO_WEAK);
        existing.setStatus(SkuProblemStatus.OPEN);
        existing.setCreatedAt(OffsetDateTime.parse("2026-03-30T00:00:00Z"));
        existing.setUpdatedAt(OffsetDateTime.parse("2026-03-30T00:00:00Z"));
        when(skuProblemRepository.findAllByShop_ShopId(77L)).thenReturn(List.of(existing));
        when(cardRepository.findAllByShop_ShopIdOrderByNmIdAsc(77L)).thenReturn(List.of());

        service.recomputeForShop(shop);

        ArgumentCaptor<List<WbSkuProblemEntity>> captor = ArgumentCaptor.forClass(List.class);
        verify(skuProblemRepository).saveAll(captor.capture());
        WbSkuProblemEntity saved = captor.getValue().getFirst();
        assertEquals(SkuProblemStatus.RESOLVED, saved.getStatus());
        assertTrue(saved.getResolvedAt() != null);
        verify(skuProblemRecommendationBridgeService).syncProblemRecommendations(shop, captor.getValue());
    }

    private void assertSavedProblem(SkuProblemType type, String suggestedAction) {
        ArgumentCaptor<List<WbSkuProblemEntity>> captor = ArgumentCaptor.forClass(List.class);
        verify(skuProblemRepository).saveAll(captor.capture());
        List<WbSkuProblemEntity> savedProblems = captor.getValue().stream()
                .filter(problem -> problem.getStatus() != SkuProblemStatus.RESOLVED)
                .toList();
        assertTrue(savedProblems.stream().anyMatch(problem ->
                problem.getProblemType() == type && suggestedAction.equals(problem.getSuggestedAction())));
        verify(skuProblemRecommendationBridgeService).syncProblemRecommendations(shop, captor.getValue());
    }

    private WbStockLevelRepository.InventoryRiskSignalProjection inventory(long totalUnits,
                                                                           long trackedSizes,
                                                                           long zeroStockSizes,
                                                                           long lowStockSizes) {
        return new WbStockLevelRepository.InventoryRiskSignalProjection() {
            @Override public Long getCardId() { return card.getId(); }
            @Override public Long getNmId() { return card.getNmId(); }
            @Override public String getProductTitle() { return card.getTitle(); }
            @Override public Boolean getCardActive() { return true; }
            @Override public Long getTrackedSizes() { return trackedSizes; }
            @Override public Long getTotalUnits() { return totalUnits; }
            @Override public Long getZeroStockSizes() { return zeroStockSizes; }
            @Override public Long getLowStockSizes() { return lowStockSizes; }
            @Override public Object getLastSyncedAt() { return OffsetDateTime.parse("2026-03-30T00:00:00Z"); }
        };
    }

    private WbAnalyticsProductSnapshotEntity snapshot(long openCount, long orderCount, int addToCartPercent, int cartToOrderPercent) {
        WbAnalyticsProductSnapshotEntity snapshot = new WbAnalyticsProductSnapshotEntity();
        snapshot.setShop(shop);
        snapshot.setCard(card);
        snapshot.setNmId(card.getNmId());
        snapshot.setTitle(card.getTitle());
        snapshot.setSelectedStartDate(LocalDate.parse("2026-03-01"));
        snapshot.setSelectedEndDate(LocalDate.parse("2026-03-30"));
        snapshot.setSelectedOpenCount(openCount);
        snapshot.setSelectedOrderCount(orderCount);
        snapshot.setSelectedAddToCartPercent(addToCartPercent);
        snapshot.setSelectedCartToOrderPercent(cartToOrderPercent);
        snapshot.setSyncedAt(OffsetDateTime.parse("2026-03-30T00:00:00Z"));
        return snapshot;
    }

    private WbSeoOpportunityEntity seo(int score) {
        WbSeoOpportunityEntity entity = new WbSeoOpportunityEntity();
        entity.setShop(shop);
        entity.setCard(card);
        entity.setNmId(card.getNmId());
        entity.setProductTitle(card.getTitle());
        entity.setScore(score);
        entity.setReasonSummary("SEO gap");
        entity.setSuggestedOptimizationFocus("Improve title");
        entity.setSignals(java.util.Map.of("source", "test"));
        entity.setCreatedAt(OffsetDateTime.parse("2026-03-30T00:00:00Z"));
        entity.setUpdatedAt(OffsetDateTime.parse("2026-03-30T00:00:00Z"));
        return entity;
    }

    private WbAdsIntelligenceEntity ads(AdsReadinessLevel level, int score) {
        WbAdsIntelligenceEntity entity = new WbAdsIntelligenceEntity();
        entity.setShop(shop);
        entity.setCard(card);
        entity.setNmId(card.getNmId());
        entity.setProductTitle(card.getTitle());
        entity.setReadinessLevel(level);
        entity.setScore(score);
        entity.setReasonSummary("Ads blocked");
        entity.setSuggestedAction("Fix readiness");
        entity.setSupportingSignals(java.util.Map.of("source", "test"));
        entity.setCreatedAt(OffsetDateTime.parse("2026-03-30T00:00:00Z"));
        entity.setUpdatedAt(OffsetDateTime.parse("2026-03-30T00:00:00Z"));
        return entity;
    }

    private WbSeasonalOpportunityEntity seasonal(SeasonalTrendDirection trendDirection, int score) {
        WbSeasonalOpportunityEntity entity = new WbSeasonalOpportunityEntity();
        entity.setShop(shop);
        entity.setCard(card);
        entity.setNmId(card.getNmId());
        entity.setProductTitle(card.getTitle());
        entity.setCardActive(true);
        entity.setSeasonalType(SeasonalOpportunityType.POST_SEASON_DEPRIORITIZE);
        entity.setTrendDirection(trendDirection);
        entity.setScore(score);
        entity.setReasonSummary("Momentum fading");
        entity.setSuggestedAction("Hold");
        entity.setSelectedStartDate(LocalDate.parse("2026-03-01"));
        entity.setSelectedEndDate(LocalDate.parse("2026-03-30"));
        entity.setSupportingSignals(java.util.Map.of("source", "test"));
        entity.setCreatedAt(OffsetDateTime.parse("2026-03-30T00:00:00Z"));
        entity.setUpdatedAt(OffsetDateTime.parse("2026-03-30T00:00:00Z"));
        return entity;
    }
}
