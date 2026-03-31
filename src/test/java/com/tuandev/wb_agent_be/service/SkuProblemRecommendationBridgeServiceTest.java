package com.tuandev.wb_agent_be.service;

import com.tuandev.wb_agent_be.domain.entity.AiAnalysisIntent;
import com.tuandev.wb_agent_be.domain.entity.AiRiskLevel;
import com.tuandev.wb_agent_be.domain.entity.RecommendationPriority;
import com.tuandev.wb_agent_be.domain.entity.RecommendationSourceType;
import com.tuandev.wb_agent_be.domain.entity.RecommendationStatus;
import com.tuandev.wb_agent_be.domain.entity.SkuProblemSeverity;
import com.tuandev.wb_agent_be.domain.entity.SkuProblemStatus;
import com.tuandev.wb_agent_be.domain.entity.SkuProblemType;
import com.tuandev.wb_agent_be.domain.entity.WbCardEntity;
import com.tuandev.wb_agent_be.domain.entity.WbRecommendationEntity;
import com.tuandev.wb_agent_be.domain.entity.WbShopEntity;
import com.tuandev.wb_agent_be.domain.entity.WbSkuProblemEntity;
import com.tuandev.wb_agent_be.domain.repository.WbRecommendationRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SkuProblemRecommendationBridgeServiceTest {

    @Mock
    private WbRecommendationRepository recommendationRepository;

    @Test
    void syncProblemRecommendation_mapsProblemToExplicitRecommendationFields() {
        SkuProblemRecommendationBridgeService service = new SkuProblemRecommendationBridgeService(recommendationRepository);
        WbShopEntity shop = shop(1L);
        WbSkuProblemEntity problem = problem(shop, SkuProblemType.SEO_WEAK, SkuProblemSeverity.HIGH, "PREPARE_LISTING_UPDATE");

        when(recommendationRepository.findFirstByShop_ShopIdAndDedupeKeyAndStatusInOrderByCreatedAtDesc(anyLong(), anyString(), anyList()))
                .thenReturn(Optional.empty());
        when(recommendationRepository.findFirstByShop_ShopIdAndDedupeKeyOrderByCreatedAtDesc(anyLong(), anyString()))
                .thenReturn(Optional.empty());
        when(recommendationRepository.save(any(WbRecommendationEntity.class))).thenAnswer(invocation -> invocation.getArgument(0));

        service.syncProblemRecommendation(shop, problem);

        ArgumentCaptor<WbRecommendationEntity> captor = ArgumentCaptor.forClass(WbRecommendationEntity.class);
        verify(recommendationRepository).save(captor.capture());
        WbRecommendationEntity saved = captor.getValue();

        assertEquals(RecommendationSourceType.SKU_PROBLEM, saved.getSourceType());
        assertEquals(problem, saved.getSkuProblem());
        assertEquals(problem.getProblemType(), saved.getProblemType());
        assertEquals(problem.getNmId(), saved.getNmId());
        assertEquals(problem.getCard().getId(), saved.getCardId());
        assertEquals(AiAnalysisIntent.SLOW_MOVERS, saved.getIntent());
        assertEquals(RecommendationPriority.HIGH, saved.getPriority());
        assertEquals(AiRiskLevel.HIGH, saved.getRiskLevel());
        assertEquals("PREPARE_LISTING_UPDATE", saved.getSuggestedAction());
        assertTrue(saved.getTitle().contains("Improve listing quality"));
    }

    @Test
    void resolvedProblem_completesOpenRecommendation() {
        SkuProblemRecommendationBridgeService service = new SkuProblemRecommendationBridgeService(recommendationRepository);
        WbShopEntity shop = shop(1L);
        WbSkuProblemEntity problem = problem(shop, SkuProblemType.OUT_OF_STOCK_RISK, SkuProblemSeverity.CRITICAL, "REFRESH_SYNC");
        problem.setStatus(SkuProblemStatus.RESOLVED);

        WbRecommendationEntity existing = new WbRecommendationEntity();
        existing.setShop(shop);
        existing.setStatus(RecommendationStatus.OPEN);
        existing.setCreatedAt(OffsetDateTime.parse("2026-03-31T01:00:00Z"));

        when(recommendationRepository.findFirstByShop_ShopIdAndDedupeKeyAndStatusInOrderByCreatedAtDesc(anyLong(), anyString(), anyList()))
                .thenReturn(Optional.of(existing));
        when(recommendationRepository.findFirstByShop_ShopIdAndDedupeKeyOrderByCreatedAtDesc(anyLong(), anyString()))
                .thenReturn(Optional.of(existing));
        when(recommendationRepository.save(any(WbRecommendationEntity.class))).thenAnswer(invocation -> invocation.getArgument(0));

        service.syncProblemRecommendation(shop, problem);

        assertEquals(RecommendationStatus.COMPLETED, existing.getStatus());
        verify(recommendationRepository).save(existing);
    }

    @Test
    void stillOpenProblem_afterCompletedRecommendation_createsFreshOpenRow() {
        SkuProblemRecommendationBridgeService service = new SkuProblemRecommendationBridgeService(recommendationRepository);
        WbShopEntity shop = shop(1L);
        WbSkuProblemEntity problem = problem(shop, SkuProblemType.SEASONAL_MOMENTUM_DROP, SkuProblemSeverity.MEDIUM, "RUN_AI_ANALYSIS");

        WbRecommendationEntity completed = new WbRecommendationEntity();
        completed.setId(99L);
        completed.setShop(shop);
        completed.setStatus(RecommendationStatus.COMPLETED);
        completed.setResolvedAt(OffsetDateTime.parse("2026-03-31T01:30:00Z"));
        completed.setCreatedAt(OffsetDateTime.parse("2026-03-31T01:00:00Z"));

        when(recommendationRepository.findFirstByShop_ShopIdAndDedupeKeyAndStatusInOrderByCreatedAtDesc(anyLong(), anyString(), anyList()))
                .thenReturn(Optional.empty());
        when(recommendationRepository.findFirstByShop_ShopIdAndDedupeKeyOrderByCreatedAtDesc(anyLong(), anyString()))
                .thenReturn(Optional.of(completed));
        when(recommendationRepository.save(any(WbRecommendationEntity.class))).thenAnswer(invocation -> invocation.getArgument(0));

        service.syncProblemRecommendation(shop, problem);

        ArgumentCaptor<WbRecommendationEntity> captor = ArgumentCaptor.forClass(WbRecommendationEntity.class);
        verify(recommendationRepository).save(captor.capture());
        WbRecommendationEntity saved = captor.getValue();

        assertNull(saved.getId());
        assertEquals(RecommendationStatus.OPEN, saved.getStatus());
        assertEquals(problem.getProblemType(), saved.getProblemType());
        assertEquals("RUN_AI_ANALYSIS", saved.getSuggestedAction());
    }

    private WbShopEntity shop(Long shopId) {
        WbShopEntity shop = new WbShopEntity();
        shop.setShopId(shopId);
        return shop;
    }

    private WbSkuProblemEntity problem(WbShopEntity shop,
                                       SkuProblemType type,
                                       SkuProblemSeverity severity,
                                       String suggestedAction) {
        WbCardEntity card = new WbCardEntity();
        card.setId(12L);
        card.setShop(shop);
        card.setNmId(523880001L);
        card.setTitle("Winter Coat");

        WbSkuProblemEntity problem = new WbSkuProblemEntity();
        problem.setShop(shop);
        problem.setCard(card);
        problem.setNmId(card.getNmId());
        problem.setProblemType(type);
        problem.setSeverity(severity);
        problem.setScore(80);
        problem.setTitle("Problem title");
        problem.setSummary("Problem summary");
        problem.setReason("Problem reason");
        problem.setSuggestedAction(suggestedAction);
        problem.setStatus(SkuProblemStatus.OPEN);
        problem.setCreatedAt(OffsetDateTime.parse("2026-03-31T01:00:00Z"));
        problem.setUpdatedAt(OffsetDateTime.parse("2026-03-31T01:00:00Z"));
        problem.setFirstDetectedAt(OffsetDateTime.parse("2026-03-31T01:00:00Z"));
        problem.setLastDetectedAt(OffsetDateTime.parse("2026-03-31T01:00:00Z"));
        return problem;
    }
}
