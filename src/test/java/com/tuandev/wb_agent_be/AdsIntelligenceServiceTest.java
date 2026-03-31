package com.tuandev.wb_agent_be;

import com.tuandev.wb_agent_be.domain.dto.ads.AdsIntelligenceListResponse;
import com.tuandev.wb_agent_be.domain.dto.ads.AdsIntelligenceSort;
import com.tuandev.wb_agent_be.domain.entity.AdsCandidateType;
import com.tuandev.wb_agent_be.domain.entity.AdsReadinessLevel;
import com.tuandev.wb_agent_be.domain.entity.ShopStatus;
import com.tuandev.wb_agent_be.domain.entity.WbAdsIntelligenceEntity;
import com.tuandev.wb_agent_be.domain.entity.WbAnalyticsProductSnapshotEntity;
import com.tuandev.wb_agent_be.domain.entity.WbCardEntity;
import com.tuandev.wb_agent_be.domain.entity.WbShopEntity;
import com.tuandev.wb_agent_be.domain.repository.WbAdsIntelligenceRepository;
import com.tuandev.wb_agent_be.domain.repository.WbAnalyticsProductSnapshotRepository;
import com.tuandev.wb_agent_be.domain.repository.WbCardRepository;
import com.tuandev.wb_agent_be.service.AdsIntelligenceService;
import com.tuandev.wb_agent_be.service.SeoOpportunityService;
import com.tuandev.wb_agent_be.service.ShopService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdsIntelligenceServiceTest {

    @Mock
    private ShopService shopService;

    @Mock
    private SeoOpportunityService seoOpportunityService;

    @Mock
    private WbCardRepository cardRepository;

    @Mock
    private WbAnalyticsProductSnapshotRepository snapshotRepository;

    @Mock
    private WbAdsIntelligenceRepository adsIntelligenceRepository;

    private AdsIntelligenceService adsIntelligenceService;

    @BeforeEach
    void setUp() {
        adsIntelligenceService = new AdsIntelligenceService(
                shopService,
                seoOpportunityService,
                cardRepository,
                snapshotRepository,
                adsIntelligenceRepository
        );
    }

    @Test
    void listIntelligence_refreshesCurrentStateUpdatesExistingAndDeletesStaleRows() {
        WbShopEntity shop = WbShopEntity.builder()
                .shopId(77L)
                .name("Ads Shop")
                .status(ShopStatus.ACTIVE)
                .build();
        when(shopService.getOwnedShopOrThrow(9L, 77L)).thenReturn(shop);

        WbAnalyticsProductSnapshotEntity latestSnapshot = new WbAnalyticsProductSnapshotEntity();
        latestSnapshot.setSelectedStartDate(LocalDate.of(2026, 3, 1));
        latestSnapshot.setSelectedEndDate(LocalDate.of(2026, 3, 28));
        when(snapshotRepository.findTopByShop_ShopIdOrderBySelectedEndDateDescIdDesc(77L))
                .thenReturn(Optional.of(latestSnapshot));

        when(adsIntelligenceRepository.findAdsSignalsByShopId(
                77L,
                LocalDate.of(2026, 3, 1),
                LocalDate.of(2026, 3, 28),
                LocalDate.of(2026, 3, 22),
                LocalDate.of(2026, 3, 28)
        )).thenReturn(List.of(
                signal(
                        501L,
                        9001L,
                        "Ready Coat",
                        true,
                        24L,
                        140L,
                        28L,
                        10L,
                        8L,
                        14,
                        31,
                        82,
                        18,
                        10,
                        35L,
                        5L,
                        0,
                        0,
                        0,
                        0,
                        LocalDate.of(2026, 3, 1),
                        LocalDate.of(2026, 3, 28),
                        "RUB"
                ),
                signal(
                        502L,
                        9002L,
                        "Low Stock Tee",
                        true,
                        2L,
                        42L,
                        6L,
                        3L,
                        2L,
                        10,
                        28,
                        80,
                        3,
                        2,
                        8L,
                        1L,
                        0,
                        0,
                        0,
                        0,
                        LocalDate.of(2026, 3, 1),
                        LocalDate.of(2026, 3, 28),
                        "RUB"
                )
        ));

        WbAdsIntelligenceEntity existing = new WbAdsIntelligenceEntity();
        existing.setId(1001L);
        existing.setShop(shop);
        WbCardEntity existingCard = new WbCardEntity();
        existingCard.setId(501L);
        existing.setCard(existingCard);
        existing.setNmId(9001L);
        existing.setCreatedAt(OffsetDateTime.parse("2026-03-20T00:00:00Z"));

        WbAdsIntelligenceEntity stale = new WbAdsIntelligenceEntity();
        stale.setId(1002L);
        stale.setShop(shop);
        WbCardEntity staleCard = new WbCardEntity();
        staleCard.setId(999L);
        stale.setCard(staleCard);
        stale.setNmId(9999L);
        stale.setCreatedAt(OffsetDateTime.parse("2026-03-19T00:00:00Z"));

        when(adsIntelligenceRepository.findAllByShop_ShopId(77L)).thenReturn(List.of(existing, stale));

        WbCardEntity lowStockReference = new WbCardEntity();
        lowStockReference.setId(502L);
        when(cardRepository.getReferenceById(502L)).thenReturn(lowStockReference);

        when(adsIntelligenceRepository.saveAll(any())).thenAnswer(invocation -> invocation.getArgument(0));

        WbAdsIntelligenceEntity savedReady = new WbAdsIntelligenceEntity();
        savedReady.setId(1001L);
        savedReady.setCard(existingCard);
        savedReady.setNmId(9001L);
        savedReady.setProductTitle("Ready Coat");
        savedReady.setCardActive(true);
        savedReady.setCandidateType(AdsCandidateType.READY_TO_PROMOTE);
        savedReady.setReadinessLevel(AdsReadinessLevel.HIGH);
        savedReady.setScore(100);
        savedReady.setReasonSummary("Healthy stock and strong conversion.");
        savedReady.setSuggestedAction("Promote now.");
        savedReady.setSupportingSignals(Map.of("totalUnits", 24));
        savedReady.setCreatedAt(OffsetDateTime.parse("2026-03-20T00:00:00Z"));
        savedReady.setUpdatedAt(OffsetDateTime.parse("2026-03-29T01:00:00Z"));

        WbAdsIntelligenceEntity savedLowStock = new WbAdsIntelligenceEntity();
        savedLowStock.setId(2002L);
        savedLowStock.setCard(lowStockReference);
        savedLowStock.setNmId(9002L);
        savedLowStock.setProductTitle("Low Stock Tee");
        savedLowStock.setCardActive(true);
        savedLowStock.setCandidateType(AdsCandidateType.DO_NOT_PROMOTE_LOW_STOCK);
        savedLowStock.setReadinessLevel(AdsReadinessLevel.BLOCKED);
        savedLowStock.setScore(30);
        savedLowStock.setReasonSummary("Inventory is too low.");
        savedLowStock.setSuggestedAction("Restock first.");
        savedLowStock.setSupportingSignals(Map.of("totalUnits", 2));
        savedLowStock.setCreatedAt(OffsetDateTime.parse("2026-03-29T01:00:00Z"));
        savedLowStock.setUpdatedAt(OffsetDateTime.parse("2026-03-29T01:00:00Z"));

        when(adsIntelligenceRepository.findFilteredByShopId(eq(77L), eq(null), eq(30), eq(true), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(savedReady, savedLowStock)));

        AdsIntelligenceListResponse response = adsIntelligenceService.listIntelligence(
                9L,
                77L,
                null,
                30,
                true,
                AdsIntelligenceSort.SCORE_DESC,
                0,
                20
        );

        ArgumentCaptor<List<WbAdsIntelligenceEntity>> saveCaptor = ArgumentCaptor.forClass(List.class);
        verify(adsIntelligenceRepository).saveAll(saveCaptor.capture());
        List<WbAdsIntelligenceEntity> savedEntities = saveCaptor.getValue();

        assertTrue(savedEntities.stream().anyMatch(entity ->
                entity.getNmId().equals(9001L)
                        && entity.getId() != null
                        && entity.getId().equals(1001L)
                        && entity.getCandidateType() == AdsCandidateType.READY_TO_PROMOTE
        ));
        assertTrue(savedEntities.stream().anyMatch(entity ->
                entity.getNmId().equals(9002L)
                        && entity.getCandidateType() == AdsCandidateType.DO_NOT_PROMOTE_LOW_STOCK
                        && entity.getReadinessLevel() == AdsReadinessLevel.BLOCKED
        ));
        verify(adsIntelligenceRepository).deleteAll(List.of(stale));

        assertEquals(2, response.items().size());
        assertEquals(AdsCandidateType.READY_TO_PROMOTE, response.items().getFirst().candidateType());
        assertEquals(100, response.items().getFirst().score());
        assertEquals(AdsCandidateType.DO_NOT_PROMOTE_LOW_STOCK, response.items().get(1).candidateType());
        assertEquals(30, response.items().get(1).score());
    }

    private WbAdsIntelligenceRepository.AdsSignalProjection signal(Long cardId,
                                                                   Long nmId,
                                                                   String productTitle,
                                                                   boolean cardActive,
                                                                   long totalUnits,
                                                                   long selectedOpenCount,
                                                                   long selectedCartCount,
                                                                   long selectedOrderCount,
                                                                   long selectedBuyoutCount,
                                                                   int selectedAddToCartPercent,
                                                                   int selectedCartToOrderPercent,
                                                                   int selectedBuyoutPercent,
                                                                   int comparisonOpenCountDynamic,
                                                                   int comparisonOrderCountDynamic,
                                                                   long recentOpenCount,
                                                                   long recentOrderCount,
                                                                   int seoMaxScore,
                                                                   int seoWeakListingScore,
                                                                   int seoLowMediaScore,
                                                                   int seoHighTrafficLowConversionScore,
                                                                   LocalDate selectedStartDate,
                                                                   LocalDate selectedEndDate,
                                                                   String currency) {
        return new WbAdsIntelligenceRepository.AdsSignalProjection() {
            @Override
            public Long getCardId() {
                return cardId;
            }

            @Override
            public Long getNmId() {
                return nmId;
            }

            @Override
            public String getProductTitle() {
                return productTitle;
            }

            @Override
            public Boolean getCardActive() {
                return cardActive;
            }

            @Override
            public Long getTotalUnits() {
                return totalUnits;
            }

            @Override
            public Long getSelectedOpenCount() {
                return selectedOpenCount;
            }

            @Override
            public Long getSelectedCartCount() {
                return selectedCartCount;
            }

            @Override
            public Long getSelectedOrderCount() {
                return selectedOrderCount;
            }

            @Override
            public Long getSelectedBuyoutCount() {
                return selectedBuyoutCount;
            }

            @Override
            public Integer getSelectedAddToCartPercent() {
                return selectedAddToCartPercent;
            }

            @Override
            public Integer getSelectedCartToOrderPercent() {
                return selectedCartToOrderPercent;
            }

            @Override
            public Integer getSelectedBuyoutPercent() {
                return selectedBuyoutPercent;
            }

            @Override
            public Integer getComparisonOpenCountDynamic() {
                return comparisonOpenCountDynamic;
            }

            @Override
            public Integer getComparisonOrderCountDynamic() {
                return comparisonOrderCountDynamic;
            }

            @Override
            public Long getRecentOpenCount() {
                return recentOpenCount;
            }

            @Override
            public Long getRecentOrderCount() {
                return recentOrderCount;
            }

            @Override
            public Integer getSeoMaxScore() {
                return seoMaxScore;
            }

            @Override
            public Integer getSeoWeakListingScore() {
                return seoWeakListingScore;
            }

            @Override
            public Integer getSeoLowMediaScore() {
                return seoLowMediaScore;
            }

            @Override
            public Integer getSeoHighTrafficLowConversionScore() {
                return seoHighTrafficLowConversionScore;
            }

            @Override
            public LocalDate getSelectedStartDate() {
                return selectedStartDate;
            }

            @Override
            public LocalDate getSelectedEndDate() {
                return selectedEndDate;
            }

            @Override
            public String getCurrency() {
                return currency;
            }
        };
    }
}
