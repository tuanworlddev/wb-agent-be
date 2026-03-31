package com.tuandev.wb_agent_be.service;

import com.tuandev.wb_agent_be.domain.entity.SeasonalOpportunityType;
import com.tuandev.wb_agent_be.domain.entity.SeasonalTrendDirection;
import com.tuandev.wb_agent_be.domain.entity.ShopStatus;
import com.tuandev.wb_agent_be.domain.entity.UserRole;
import com.tuandev.wb_agent_be.domain.entity.UserStatus;
import com.tuandev.wb_agent_be.domain.entity.WbAnalyticsProductSnapshotEntity;
import com.tuandev.wb_agent_be.domain.entity.WbCardEntity;
import com.tuandev.wb_agent_be.domain.entity.WbSeasonalOpportunityEntity;
import com.tuandev.wb_agent_be.domain.entity.WbShopEntity;
import com.tuandev.wb_agent_be.domain.entity.WbUserEntity;
import com.tuandev.wb_agent_be.domain.repository.WbAnalyticsProductSnapshotRepository;
import com.tuandev.wb_agent_be.domain.repository.WbCardRepository;
import com.tuandev.wb_agent_be.domain.repository.WbSeasonalOpportunityRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SeasonalScoringServiceTest {

    private ShopService shopService;
    private AdsIntelligenceService adsIntelligenceService;
    private WbCardRepository cardRepository;
    private WbAnalyticsProductSnapshotRepository snapshotRepository;
    private WbSeasonalOpportunityRepository seasonalOpportunityRepository;
    private SeasonalScoringService seasonalScoringService;
    private WbShopEntity shop;

    @BeforeEach
    void setUp() {
        shopService = mock(ShopService.class);
        adsIntelligenceService = mock(AdsIntelligenceService.class);
        cardRepository = mock(WbCardRepository.class);
        snapshotRepository = mock(WbAnalyticsProductSnapshotRepository.class);
        seasonalOpportunityRepository = mock(WbSeasonalOpportunityRepository.class);
        seasonalScoringService = new SeasonalScoringService(
                shopService,
                adsIntelligenceService,
                cardRepository,
                snapshotRepository,
                seasonalOpportunityRepository
        );

        WbUserEntity user = WbUserEntity.builder()
                .email("seasonal@test.com")
                .passwordHash("hash")
                .role(UserRole.ROLE_SELLER)
                .status(UserStatus.ACTIVE)
                .build();
        shop = WbShopEntity.builder()
                .user(user)
                .name("Seasonal Shop")
                .status(ShopStatus.ACTIVE)
                .build();
        shop.setShopId(99L);

        WbAnalyticsProductSnapshotEntity latestSnapshot = new WbAnalyticsProductSnapshotEntity();
        latestSnapshot.setSelectedStartDate(LocalDate.of(2026, 3, 1));
        latestSnapshot.setSelectedEndDate(LocalDate.of(2026, 3, 28));
        when(snapshotRepository.findTopByShop_ShopIdOrderBySelectedEndDateDescIdDesc(99L))
                .thenReturn(Optional.of(latestSnapshot));

        when(cardRepository.getReferenceById(1L)).thenReturn(cardRef(1L));
        when(cardRepository.getReferenceById(2L)).thenReturn(cardRef(2L));
        when(cardRepository.getReferenceById(3L)).thenReturn(cardRef(3L));
        when(cardRepository.getReferenceById(4L)).thenReturn(cardRef(4L));
    }

    @Test
    void refreshCurrentState_classifiesTrendAndUpdatesCurrentRowsWithoutDuplicates() {
        WbSeasonalOpportunityEntity existing = existingRow(11002L);
        WbSeasonalOpportunityEntity stale = existingRow(99999L);

        when(seasonalOpportunityRepository.findAllByShop_ShopId(99L))
                .thenReturn(List.of(existing, stale));
        when(seasonalOpportunityRepository.findSeasonalSignalsByShopId(
                99L,
                LocalDate.of(2026, 3, 1),
                LocalDate.of(2026, 3, 28),
                LocalDate.of(2026, 3, 22),
                LocalDate.of(2026, 3, 24),
                LocalDate.of(2026, 3, 25),
                LocalDate.of(2026, 3, 28)))
                .thenReturn(List.of(
                        signal(1L, 11001L, "Push Parka", true, 24L, 90L, 18L, 8L, 14, 30, 28, 20L, 60L, 2L, 6L,
                                "READY_TO_PROMOTE", 82),
                        signal(2L, 11002L, "Risky Dress", true, 2L, 80L, 12L, 5L, 10, 24, 20, 15L, 48L, 1L, 4L,
                                "DO_NOT_PROMOTE_LOW_STOCK", 20),
                        signal(3L, 11003L, "Post Season Boots", true, 18L, 18L, 3L, 1L, 8, 20, -28, 36L, 8L, 4L, 0L,
                                "WARM_UP_CANDIDATE", 48),
                        signal(4L, 11004L, "No Signal Bag", true, 9L, 7L, 1L, 0L, 6, 10, 0, 5L, 5L, 0L, 0L,
                                "WARM_UP_CANDIDATE", 40)
                ));
        when(seasonalOpportunityRepository.saveAll(anyList())).thenAnswer(invocation -> invocation.getArgument(0));

        seasonalScoringService.refreshCurrentState(shop);

        verify(adsIntelligenceService).refreshCurrentState(shop);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<WbSeasonalOpportunityEntity>> saveCaptor = ArgumentCaptor.forClass(List.class);
        verify(seasonalOpportunityRepository).saveAll(saveCaptor.capture());
        List<WbSeasonalOpportunityEntity> saved = saveCaptor.getValue();

        assertEquals(4, saved.size());
        assertTrue(saved.stream().anyMatch(entity -> entity.getNmId().equals(11001L)
                && entity.getSeasonalType() == SeasonalOpportunityType.IN_SEASON_PUSH
                && entity.getTrendDirection() == SeasonalTrendDirection.RISING));
        assertTrue(saved.stream().anyMatch(entity -> entity.getNmId().equals(11002L)
                && entity.getSeasonalType() == SeasonalOpportunityType.IN_SEASON_BUT_STOCK_RISK
                && entity.getId().equals(existing.getId())));
        assertTrue(saved.stream().anyMatch(entity -> entity.getNmId().equals(11003L)
                && entity.getSeasonalType() == SeasonalOpportunityType.POST_SEASON_DEPRIORITIZE
                && entity.getTrendDirection() == SeasonalTrendDirection.FALLING));
        assertTrue(saved.stream().anyMatch(entity -> entity.getNmId().equals(11004L)
                && entity.getScore() <= 50));

        verify(seasonalOpportunityRepository).deleteAll(List.of(stale));
    }

    @Test
    void refreshCurrentState_skipsDeleteWhenNothingIsStale() {
        when(seasonalOpportunityRepository.findAllByShop_ShopId(99L)).thenReturn(List.of());
        when(seasonalOpportunityRepository.findSeasonalSignalsByShopId(
                99L,
                LocalDate.of(2026, 3, 1),
                LocalDate.of(2026, 3, 28),
                LocalDate.of(2026, 3, 22),
                LocalDate.of(2026, 3, 24),
                LocalDate.of(2026, 3, 25),
                LocalDate.of(2026, 3, 28)))
                .thenReturn(List.of(signal(1L, 11001L, "Warmup Tee", true, 14L, 20L, 4L, 1L, 8, 18, 12,
                        8L, 18L, 0L, 1L, "SEASONAL_TEST_CANDIDATE", 68)));
        when(seasonalOpportunityRepository.saveAll(anyList())).thenAnswer(invocation -> invocation.getArgument(0));

        seasonalScoringService.refreshCurrentState(shop);

        verify(seasonalOpportunityRepository, never()).deleteAll(anyList());
    }

    private WbCardEntity cardRef(Long id) {
        WbCardEntity card = new WbCardEntity();
        card.setId(id);
        return card;
    }

    private WbSeasonalOpportunityEntity existingRow(Long nmId) {
        WbSeasonalOpportunityEntity entity = new WbSeasonalOpportunityEntity();
        entity.setId(nmId);
        entity.setShop(shop);
        entity.setCard(cardRef(2L));
        entity.setNmId(nmId);
        entity.setProductTitle("Existing");
        entity.setCardActive(true);
        entity.setSeasonalType(SeasonalOpportunityType.NO_CLEAR_SIGNAL);
        entity.setTrendDirection(SeasonalTrendDirection.FLAT);
        entity.setScore(25);
        entity.setReasonSummary("old");
        entity.setSuggestedAction("old");
        entity.setSupportingSignals(Map.of());
        entity.setCreatedAt(OffsetDateTime.now().minusDays(1));
        entity.setUpdatedAt(OffsetDateTime.now().minusDays(1));
        return entity;
    }

    private WbSeasonalOpportunityRepository.SeasonalSignalProjection signal(Long cardId,
                                                                            Long nmId,
                                                                            String title,
                                                                            boolean active,
                                                                            Long totalUnits,
                                                                            Long selectedOpenCount,
                                                                            Long selectedCartCount,
                                                                            Long selectedOrderCount,
                                                                            Integer addToCartPercent,
                                                                            Integer cartToOrderPercent,
                                                                            Integer comparisonOpenDynamic,
                                                                            Long firstHalfOpenCount,
                                                                            Long lastHalfOpenCount,
                                                                            Long firstHalfOrderCount,
                                                                            Long lastHalfOrderCount,
                                                                            String adsCandidateType,
                                                                            Integer adsScore) {
        return new WbSeasonalOpportunityRepository.SeasonalSignalProjection() {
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
                return title;
            }

            @Override
            public Boolean getCardActive() {
                return active;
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
            public Integer getSelectedAddToCartPercent() {
                return addToCartPercent;
            }

            @Override
            public Integer getSelectedCartToOrderPercent() {
                return cartToOrderPercent;
            }

            @Override
            public Integer getComparisonOpenCountDynamic() {
                return comparisonOpenDynamic;
            }

            @Override
            public Integer getComparisonOrderCountDynamic() {
                return comparisonOpenDynamic;
            }

            @Override
            public Long getFirstHalfOpenCount() {
                return firstHalfOpenCount;
            }

            @Override
            public Long getLastHalfOpenCount() {
                return lastHalfOpenCount;
            }

            @Override
            public Long getFirstHalfOrderCount() {
                return firstHalfOrderCount;
            }

            @Override
            public Long getLastHalfOrderCount() {
                return lastHalfOrderCount;
            }

            @Override
            public String getAdsCandidateType() {
                return adsCandidateType;
            }

            @Override
            public Integer getAdsScore() {
                return adsScore;
            }

            @Override
            public String getAdsReadinessLevel() {
                return "MEDIUM";
            }

            @Override
            public LocalDate getSelectedStartDate() {
                return LocalDate.of(2026, 3, 1);
            }

            @Override
            public LocalDate getSelectedEndDate() {
                return LocalDate.of(2026, 3, 28);
            }

            @Override
            public String getCurrency() {
                return "RUB";
            }
        };
    }
}
