package com.tuandev.wb_agent_be.service;

import com.tuandev.wb_agent_be.config.CompetitorProperties;
import com.tuandev.wb_agent_be.domain.dto.competitor.CompetitorTargetCreateRequest;
import com.tuandev.wb_agent_be.domain.entity.CompetitorPricePosition;
import com.tuandev.wb_agent_be.domain.entity.CompetitorStrength;
import com.tuandev.wb_agent_be.domain.entity.ControlPlaneConfigKey;
import com.tuandev.wb_agent_be.domain.entity.ResearchSourceType;
import com.tuandev.wb_agent_be.domain.entity.ShopStatus;
import com.tuandev.wb_agent_be.domain.entity.UserRole;
import com.tuandev.wb_agent_be.domain.entity.UserStatus;
import com.tuandev.wb_agent_be.domain.entity.WbAnalyticsProductSnapshotEntity;
import com.tuandev.wb_agent_be.domain.entity.WbCardEntity;
import com.tuandev.wb_agent_be.domain.entity.WbCompetitorInsightEntity;
import com.tuandev.wb_agent_be.domain.entity.WbCompetitorTargetEntity;
import com.tuandev.wb_agent_be.domain.entity.WbShopEntity;
import com.tuandev.wb_agent_be.domain.entity.WbUserEntity;
import com.tuandev.wb_agent_be.domain.repository.WbAnalyticsProductSnapshotRepository;
import com.tuandev.wb_agent_be.domain.repository.WbCardRepository;
import com.tuandev.wb_agent_be.domain.repository.WbCompetitorChangeLogRepository;
import com.tuandev.wb_agent_be.domain.repository.WbCompetitorInsightRepository;
import com.tuandev.wb_agent_be.domain.repository.WbCompetitorSnapshotRepository;
import com.tuandev.wb_agent_be.domain.repository.WbCompetitorTargetRepository;
import com.tuandev.wb_agent_be.integration.wb.client.WbPublicCompetitorClient;
import com.tuandev.wb_agent_be.integration.wb.client.WbPublicCompetitorParser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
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

class CompetitorIntelligenceServiceTest {

    private ShopService shopService;
    private WbCardRepository cardRepository;
    private WbAnalyticsProductSnapshotRepository snapshotRepository;
    private WbCompetitorTargetRepository competitorTargetRepository;
    private WbCompetitorSnapshotRepository competitorSnapshotRepository;
    private WbCompetitorChangeLogRepository competitorChangeLogRepository;
    private WbCompetitorInsightRepository competitorInsightRepository;
    private WbPublicCompetitorClient publicCompetitorClient;
    private WbPublicCompetitorParser parser;
    private ControlPlaneService controlPlaneService;
    private ResearchAugmentationService researchAugmentationService;
    private CompetitorIntelligenceService service;
    private WbShopEntity shop;

    @BeforeEach
    void setUp() {
        shopService = mock(ShopService.class);
        cardRepository = mock(WbCardRepository.class);
        snapshotRepository = mock(WbAnalyticsProductSnapshotRepository.class);
        competitorTargetRepository = mock(WbCompetitorTargetRepository.class);
        competitorSnapshotRepository = mock(WbCompetitorSnapshotRepository.class);
        competitorChangeLogRepository = mock(WbCompetitorChangeLogRepository.class);
        competitorInsightRepository = mock(WbCompetitorInsightRepository.class);
        publicCompetitorClient = mock(WbPublicCompetitorClient.class);
        parser = mock(WbPublicCompetitorParser.class);
        controlPlaneService = mock(ControlPlaneService.class);
        researchAugmentationService = mock(ResearchAugmentationService.class);

        CompetitorProperties properties = new CompetitorProperties();
        properties.setRequestDelay(Duration.ZERO);
        properties.setStaleAfter(Duration.ofHours(6));
        properties.setMaxTargetsPerRefresh(3);

        service = new CompetitorIntelligenceService(
                shopService,
                properties,
                cardRepository,
                snapshotRepository,
                competitorTargetRepository,
                competitorSnapshotRepository,
                competitorChangeLogRepository,
                competitorInsightRepository,
                publicCompetitorClient,
                parser,
                controlPlaneService,
                researchAugmentationService
        );
        when(controlPlaneService.isFeatureEnabled(ControlPlaneConfigKey.FEATURE_COMPETITOR_RESEARCH)).thenReturn(true);
        when(controlPlaneService.isResearchSourceAllowed(ResearchSourceType.WB_PUBLIC_PRODUCT_PAGE)).thenReturn(true);
        when(researchAugmentationService.retrieveForPath(org.mockito.ArgumentMatchers.eq(ResearchAugmentationService.ResearchRuntimePath.COMPETITOR_REASONING), org.mockito.ArgumentMatchers.any()))
                .thenReturn(ResearchAugmentationService.ResearchAugmentationBundle.empty(
                        ResearchAugmentationService.ResearchRuntimePath.COMPETITOR_REASONING,
                        "query"
                ));

        WbUserEntity user = WbUserEntity.builder()
                .email("competitor@test.com")
                .passwordHash("hash")
                .role(UserRole.ROLE_SELLER)
                .status(UserStatus.ACTIVE)
                .build();
        shop = WbShopEntity.builder()
                .user(user)
                .name("Competitor Shop")
                .status(ShopStatus.ACTIVE)
                .build();
        shop.setShopId(77L);

        WbAnalyticsProductSnapshotEntity latest = new WbAnalyticsProductSnapshotEntity();
        latest.setSelectedStartDate(LocalDate.of(2026, 3, 1));
        latest.setSelectedEndDate(LocalDate.of(2026, 3, 28));
        when(snapshotRepository.findTopByShop_ShopIdOrderBySelectedEndDateDescIdDesc(77L))
                .thenReturn(Optional.of(latest));
        when(cardRepository.getReferenceById(1L)).thenReturn(cardRef(1L));
    }

    @Test
    void refreshCurrentState_updatesInsightsWithoutDuplicates() {
        WbCompetitorTargetEntity target = target(1L, 1L, 81001L, 91001L, "Push Coat");
        WbCompetitorInsightEntity existing = existingInsight(81001L);
        WbCompetitorInsightEntity stale = existingInsight(99999L);

        when(competitorTargetRepository.findAllByShop_ShopIdAndIsActiveTrueOrderByUpdatedAtDesc(77L))
                .thenReturn(List.of(target));
        when(publicCompetitorClient.observeProduct(91001L, "Push Coat"))
                .thenReturn(new WbPublicCompetitorClient.ObservedCompetitorSnapshot(
                        91001L,
                        "Competitor Coat",
                        new BigDecimal("2399.00"),
                        new BigDecimal("4.90"),
                        180,
                        7,
                        5,
                        Map.of("id", 91001L)
                ));
        when(competitorSnapshotRepository.findByCompetitorTarget_Id(1L)).thenReturn(Optional.empty());
        when(competitorInsightRepository.findAllByShop_ShopId(77L)).thenReturn(List.of(existing, stale));
        when(competitorInsightRepository.findCompetitorSignalsByShopId(
                77L,
                LocalDate.of(2026, 3, 1),
                LocalDate.of(2026, 3, 28)))
                .thenReturn(List.of(signal()));
        when(competitorInsightRepository.saveAll(anyList())).thenAnswer(invocation -> invocation.getArgument(0));

        service.refreshCurrentState(shop);

        verify(competitorSnapshotRepository).save(org.mockito.ArgumentMatchers.any());
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<WbCompetitorInsightEntity>> saveCaptor = ArgumentCaptor.forClass(List.class);
        verify(competitorInsightRepository).saveAll(saveCaptor.capture());
        List<WbCompetitorInsightEntity> saved = saveCaptor.getValue();

        assertEquals(1, saved.size());
        assertEquals(existing.getId(), saved.getFirst().getId());
        assertEquals(CompetitorPricePosition.PREMIUM, saved.getFirst().getPricePosition());
        assertEquals(CompetitorStrength.WEAKER, saved.getFirst().getContentStrength());
        assertEquals(CompetitorStrength.WEAKER, saved.getFirst().getImageStrength());
        assertTrue(saved.getFirst().getScore() > 0);
        verify(competitorInsightRepository).deleteAll(List.of(stale));
    }

    @Test
    void upsertTarget_reusesExistingBusinessKeyWithoutDuplicates() {
        when(shopService.getOwnedShopOrThrow(7L, 77L)).thenReturn(shop);
        WbCardEntity sellerCard = cardRef(1L);
        sellerCard.setShop(shop);
        sellerCard.setNmId(81001L);
        when(cardRepository.findByIdAndShop_ShopId(1L, 77L)).thenReturn(Optional.of(sellerCard));

        WbCompetitorTargetEntity existing = target(15L, 1L, 81001L, 91001L, "Old");
        when(competitorTargetRepository.findByShop_ShopIdAndSellerCard_IdAndCompetitorNmId(77L, 1L, 91001L))
                .thenReturn(Optional.of(existing));
        when(competitorTargetRepository.save(existing)).thenReturn(existing);

        CompetitorIntelligenceService.UpsertTargetResult result = service.upsertTarget(
                7L,
                77L,
                new CompetitorTargetCreateRequest(1L, null, 91001L, null, "New keyword", "Coats")
        );

        assertTrue(!result.created());
        assertEquals(15L, result.response().id());
        assertEquals("New keyword", existing.getKeywordLabel());
        assertEquals("Coats", existing.getCategoryLabel());
    }

    @Test
    void rebuildInsightsFromPersistedSnapshots_skipsDeleteWhenNothingIsStale() {
        when(competitorInsightRepository.findAllByShop_ShopId(77L)).thenReturn(List.of());
        when(competitorInsightRepository.findCompetitorSignalsByShopId(
                77L,
                LocalDate.of(2026, 3, 1),
                LocalDate.of(2026, 3, 28)))
                .thenReturn(List.of(signal()));
        when(competitorInsightRepository.saveAll(anyList())).thenAnswer(invocation -> invocation.getArgument(0));

        service.rebuildInsightsFromPersistedSnapshots(shop);

        verify(competitorInsightRepository, never()).deleteAll(anyList());
    }

    @Test
    void rebuildInsightsFromPersistedSnapshots_addsResearchUsageMetadata() {
        when(competitorInsightRepository.findAllByShop_ShopId(77L)).thenReturn(List.of());
        when(competitorInsightRepository.findCompetitorSignalsByShopId(
                77L,
                LocalDate.of(2026, 3, 1),
                LocalDate.of(2026, 3, 28)))
                .thenReturn(List.of(signal()));
        when(competitorInsightRepository.saveAll(anyList())).thenAnswer(invocation -> invocation.getArgument(0));
        when(researchAugmentationService.retrieveForPath(org.mockito.ArgumentMatchers.eq(ResearchAugmentationService.ResearchRuntimePath.COMPETITOR_REASONING), org.mockito.ArgumentMatchers.any()))
                .thenReturn(new ResearchAugmentationService.ResearchAugmentationBundle(
                        "COMPETITOR_REASONING",
                        "listing content richness attributes",
                        List.of(Map.of("sourceId", 2L, "sourceType", "INTERNAL_DOCUMENT", "title", "COMPETITOR_INTELLIGENCE.md", "sourceReference", "COMPETITOR_INTELLIGENCE.md", "chunkIndex", 0)),
                        List.of("INTERNAL_DOCUMENT"),
                        "Approved INTERNAL_DOCUMENT guidance from COMPETITOR_INTELLIGENCE.md was used as bounded reference context for competitor reasoning."
                ));

        service.rebuildInsightsFromPersistedSnapshots(shop);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<WbCompetitorInsightEntity>> saveCaptor = ArgumentCaptor.forClass(List.class);
        verify(competitorInsightRepository).saveAll(saveCaptor.capture());
        WbCompetitorInsightEntity saved = saveCaptor.getValue().getFirst();
        assertEquals("COMPETITOR_REASONING", saved.getSupportingSignals().get("researchRuntimePath"));
        assertEquals(List.of("INTERNAL_DOCUMENT"), saved.getSupportingSignals().get("usedResearchSourceTypes"));
        assertTrue(saved.getGapSummary().contains("bounded reference context for competitor reasoning"));
    }

    private WbCardEntity cardRef(Long id) {
        WbCardEntity card = new WbCardEntity();
        card.setId(id);
        return card;
    }

    private WbCompetitorTargetEntity target(Long id, Long cardId, Long sellerNmId, Long competitorNmId, String keywordLabel) {
        WbCompetitorTargetEntity target = new WbCompetitorTargetEntity();
        target.setId(id);
        target.setShop(shop);
        target.setSellerCard(cardRef(cardId));
        target.setSellerNmId(sellerNmId);
        target.setCompetitorNmId(competitorNmId);
        target.setKeywordLabel(keywordLabel);
        target.setCompetitorUrl("https://www.wildberries.ru/catalog/" + competitorNmId + "/detail.aspx");
        target.setIsActive(true);
        target.setCreatedAt(OffsetDateTime.now().minusDays(1));
        target.setUpdatedAt(OffsetDateTime.now().minusMinutes(1));
        return target;
    }

    private WbCompetitorInsightEntity existingInsight(Long nmId) {
        WbCompetitorInsightEntity entity = new WbCompetitorInsightEntity();
        entity.setId(nmId);
        entity.setShop(shop);
        entity.setCard(cardRef(1L));
        entity.setNmId(nmId);
        entity.setProductTitle("Existing");
        entity.setScore(10);
        entity.setPricePosition(CompetitorPricePosition.UNKNOWN);
        entity.setContentStrength(CompetitorStrength.UNKNOWN);
        entity.setImageStrength(CompetitorStrength.UNKNOWN);
        entity.setReviewStrength(CompetitorStrength.UNKNOWN);
        entity.setGapSummary("old");
        entity.setSuggestedImprovements("old");
        entity.setSupportingSignals(Map.of());
        entity.setCreatedAt(OffsetDateTime.now().minusDays(1));
        entity.setUpdatedAt(OffsetDateTime.now().minusDays(1));
        return entity;
    }

    private WbCompetitorInsightRepository.CompetitorSignalProjection signal() {
        return new WbCompetitorInsightRepository.CompetitorSignalProjection() {
            @Override
            public Long getCardId() {
                return 1L;
            }

            @Override
            public Long getNmId() {
                return 81001L;
            }

            @Override
            public String getProductTitle() {
                return "Seller Coat";
            }

            @Override
            public Boolean getCardActive() {
                return true;
            }

            @Override
            public Integer getSellerTitleLength() {
                return 14;
            }

            @Override
            public Integer getSellerDescriptionLength() {
                return 48;
            }

            @Override
            public Integer getSellerPhotoCount() {
                return 2;
            }

            @Override
            public Integer getSellerCharacteristicCount() {
                return 1;
            }

            @Override
            public Double getSellerObservedPrice() {
                return 2899.0;
            }

            @Override
            public Double getSellerProductRating() {
                return 4.2;
            }

            @Override
            public Long getSelectedOpenCount() {
                return 80L;
            }

            @Override
            public Long getTotalUnits() {
                return 14L;
            }

            @Override
            public Integer getSeoMaxScore() {
                return 70;
            }

            @Override
            public Integer getAdsScore() {
                return 65;
            }

            @Override
            public Integer getCompetitorCount() {
                return 1;
            }

            @Override
            public Double getCompetitorMedianPrice() {
                return 2399.0;
            }

            @Override
            public Double getCompetitorAvgRating() {
                return 4.8;
            }

            @Override
            public Double getCompetitorAvgReviewCount() {
                return 180.0;
            }

            @Override
            public Double getCompetitorAvgImageCount() {
                return 7.0;
            }

            @Override
            public Double getCompetitorAvgAttributeRichness() {
                return 5.0;
            }

            @Override
            public Instant getLatestObservedAt() {
                return Instant.parse("2026-03-30T04:00:00Z");
            }
        };
    }
}
