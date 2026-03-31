package com.tuandev.wb_agent_be;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tuandev.wb_agent_be.domain.dto.seo.SeoOpportunityListResponse;
import com.tuandev.wb_agent_be.domain.dto.seo.SeoOpportunitySort;
import com.tuandev.wb_agent_be.domain.entity.SeoOpportunityType;
import com.tuandev.wb_agent_be.domain.entity.ShopStatus;
import com.tuandev.wb_agent_be.domain.entity.WbAnalyticsProductSnapshotEntity;
import com.tuandev.wb_agent_be.domain.entity.WbCardEntity;
import com.tuandev.wb_agent_be.domain.entity.WbSeoOpportunityEntity;
import com.tuandev.wb_agent_be.domain.entity.WbShopEntity;
import com.tuandev.wb_agent_be.domain.repository.WbAnalyticsProductSnapshotRepository;
import com.tuandev.wb_agent_be.domain.repository.WbCardRepository;
import com.tuandev.wb_agent_be.domain.repository.WbSeoOpportunityRepository;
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
class SeoOpportunityServiceTest {

    @Mock
    private ShopService shopService;

    @Mock
    private WbCardRepository cardRepository;

    @Mock
    private WbAnalyticsProductSnapshotRepository snapshotRepository;

    @Mock
    private WbSeoOpportunityRepository seoOpportunityRepository;

    private SeoOpportunityService seoOpportunityService;

    @BeforeEach
    void setUp() {
        seoOpportunityService = new SeoOpportunityService(
                shopService,
                cardRepository,
                snapshotRepository,
                seoOpportunityRepository,
                new ObjectMapper()
        );
    }

    @Test
    void listOpportunities_refreshesCurrentStateUpdatesExistingAndDeletesStaleRows() {
        WbShopEntity shop = WbShopEntity.builder()
                .shopId(77L)
                .name("SEO Shop")
                .status(ShopStatus.ACTIVE)
                .build();
        when(shopService.getOwnedShopOrThrow(9L, 77L)).thenReturn(shop);

        WbAnalyticsProductSnapshotEntity latestSnapshot = new WbAnalyticsProductSnapshotEntity();
        latestSnapshot.setSelectedStartDate(LocalDate.of(2026, 3, 1));
        latestSnapshot.setSelectedEndDate(LocalDate.of(2026, 3, 28));
        when(snapshotRepository.findTopByShop_ShopIdOrderBySelectedEndDateDescIdDesc(77L)).thenReturn(Optional.of(latestSnapshot));

        when(seoOpportunityRepository.findSeoSignalsByShopId(77L, LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 28)))
                .thenReturn(List.of(signal(
                        501L,
                        9001L,
                        "Thin Listing Jacket",
                        true,
                        18,
                        20,
                        1,
                        1,
                        8L,
                        140L,
                        6L,
                        1L,
                        4,
                        12
                )));

        WbSeoOpportunityEntity existing = new WbSeoOpportunityEntity();
        existing.setId(1001L);
        existing.setShop(shop);
        WbCardEntity existingCard = new WbCardEntity();
        existingCard.setId(501L);
        existing.setCard(existingCard);
        existing.setNmId(9001L);
        existing.setOpportunityType(SeoOpportunityType.WEAK_LISTING_METADATA);
        existing.setCreatedAt(OffsetDateTime.parse("2026-03-20T00:00:00Z"));

        WbSeoOpportunityEntity stale = new WbSeoOpportunityEntity();
        stale.setId(1002L);
        stale.setShop(shop);
        WbCardEntity staleCard = new WbCardEntity();
        staleCard.setId(777L);
        stale.setCard(staleCard);
        stale.setNmId(9999L);
        stale.setOpportunityType(SeoOpportunityType.INACTIVE_BUT_DEMANDED);
        stale.setCreatedAt(OffsetDateTime.parse("2026-03-19T00:00:00Z"));

        when(seoOpportunityRepository.findAllByShop_ShopId(77L)).thenReturn(List.of(existing, stale));

        WbCardEntity cardReference = new WbCardEntity();
        cardReference.setId(501L);
        when(cardRepository.getReferenceById(501L)).thenReturn(cardReference);
        when(seoOpportunityRepository.saveAll(any())).thenAnswer(invocation -> invocation.getArgument(0));

        WbSeoOpportunityEntity savedHighTraffic = new WbSeoOpportunityEntity();
        savedHighTraffic.setId(2001L);
        savedHighTraffic.setCard(cardReference);
        savedHighTraffic.setNmId(9001L);
        savedHighTraffic.setProductTitle("Thin Listing Jacket");
        savedHighTraffic.setCardActive(true);
        savedHighTraffic.setOpportunityType(SeoOpportunityType.HIGH_TRAFFIC_LOW_CONVERSION);
        savedHighTraffic.setScore(90);
        savedHighTraffic.setReasonSummary("Product draws traffic but converts weakly.");
        savedHighTraffic.setSuggestedOptimizationFocus("Improve the hero content.");
        savedHighTraffic.setSignals(Map.of("openCount", 140));
        savedHighTraffic.setCreatedAt(OffsetDateTime.parse("2026-03-29T01:00:00Z"));
        savedHighTraffic.setUpdatedAt(OffsetDateTime.parse("2026-03-29T01:00:00Z"));

        WbSeoOpportunityEntity savedMetadata = new WbSeoOpportunityEntity();
        savedMetadata.setId(1001L);
        savedMetadata.setCard(cardReference);
        savedMetadata.setNmId(9001L);
        savedMetadata.setProductTitle("Thin Listing Jacket");
        savedMetadata.setCardActive(true);
        savedMetadata.setOpportunityType(SeoOpportunityType.WEAK_LISTING_METADATA);
        savedMetadata.setScore(70);
        savedMetadata.setReasonSummary("Listing metadata is underpowered.");
        savedMetadata.setSuggestedOptimizationFocus("Expand description.");
        savedMetadata.setSignals(Map.of("descriptionLength", 20));
        savedMetadata.setCreatedAt(OffsetDateTime.parse("2026-03-20T00:00:00Z"));
        savedMetadata.setUpdatedAt(OffsetDateTime.parse("2026-03-29T01:00:00Z"));

        when(seoOpportunityRepository.findFilteredByShopId(eq(77L), eq(null), eq(60), eq(true), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(savedHighTraffic, savedMetadata)));

        SeoOpportunityListResponse response = seoOpportunityService.listOpportunities(
                9L,
                77L,
                null,
                60,
                true,
                SeoOpportunitySort.SCORE_DESC,
                0,
                20
        );

        ArgumentCaptor<List<WbSeoOpportunityEntity>> saveCaptor = ArgumentCaptor.forClass(List.class);
        verify(seoOpportunityRepository).saveAll(saveCaptor.capture());
        List<WbSeoOpportunityEntity> savedEntities = saveCaptor.getValue();

        assertTrue(savedEntities.stream().anyMatch(entity -> entity.getOpportunityType() == SeoOpportunityType.WEAK_LISTING_METADATA
                && entity.getId() != null
                && entity.getId().equals(1001L)));
        assertTrue(savedEntities.stream().anyMatch(entity -> entity.getOpportunityType() == SeoOpportunityType.HIGH_TRAFFIC_LOW_CONVERSION));
        verify(seoOpportunityRepository).deleteAll(List.of(stale));

        assertEquals(2, response.items().size());
        assertEquals(SeoOpportunityType.HIGH_TRAFFIC_LOW_CONVERSION, response.items().getFirst().opportunityType());
        assertEquals(90, response.items().getFirst().score());
        assertEquals(70, response.items().get(1).score());
    }

    private WbSeoOpportunityRepository.SeoSignalProjection signal(Long cardId,
                                                                  Long nmId,
                                                                  String productTitle,
                                                                  boolean cardActive,
                                                                  int titleLength,
                                                                  int descriptionLength,
                                                                  int photoCount,
                                                                  int characteristicCount,
                                                                  long totalUnits,
                                                                  long selectedOpenCount,
                                                                  long selectedCartCount,
                                                                  long selectedOrderCount,
                                                                  int selectedAddToCartPercent,
                                                                  int selectedCartToOrderPercent) {
        return new WbSeoOpportunityRepository.SeoSignalProjection() {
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
            public Integer getTitleLength() {
                return titleLength;
            }

            @Override
            public Integer getDescriptionLength() {
                return descriptionLength;
            }

            @Override
            public String getPhotosJson() {
                return jsonArray(photoCount);
            }

            @Override
            public String getCharacteristicsJson() {
                return jsonArray(characteristicCount);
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
                return selectedAddToCartPercent;
            }

            @Override
            public Integer getSelectedCartToOrderPercent() {
                return selectedCartToOrderPercent;
            }

            @Override
            public Integer getComparisonOpenCountDynamic() {
                return 12;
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

    private String jsonArray(int count) {
        if (count <= 0) {
            return "[]";
        }
        return "[" + "{},".repeat(count - 1) + "{}]";
    }
}
