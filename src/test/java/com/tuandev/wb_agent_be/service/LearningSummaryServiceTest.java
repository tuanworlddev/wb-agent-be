package com.tuandev.wb_agent_be.service;

import com.tuandev.wb_agent_be.domain.entity.ActionOutcomeEvaluationResult;
import com.tuandev.wb_agent_be.domain.entity.ActionPlanIntent;
import com.tuandev.wb_agent_be.domain.entity.ActionPlanRiskLevel;
import com.tuandev.wb_agent_be.domain.entity.ActionType;
import com.tuandev.wb_agent_be.domain.entity.LearningScopeType;
import com.tuandev.wb_agent_be.domain.entity.ShopStatus;
import com.tuandev.wb_agent_be.domain.entity.UserRole;
import com.tuandev.wb_agent_be.domain.entity.UserStatus;
import com.tuandev.wb_agent_be.domain.entity.WbActionOutcomeEntity;
import com.tuandev.wb_agent_be.domain.entity.WbActionPlanEntity;
import com.tuandev.wb_agent_be.domain.entity.WbLearningSummaryEntity;
import com.tuandev.wb_agent_be.domain.entity.WbShopEntity;
import com.tuandev.wb_agent_be.domain.entity.WbUserEntity;
import com.tuandev.wb_agent_be.domain.repository.WbActionOutcomeRepository;
import com.tuandev.wb_agent_be.domain.repository.WbLearningSummaryRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LearningSummaryServiceTest {

    @Mock
    private ShopService shopService;
    @Mock
    private WbActionOutcomeRepository actionOutcomeRepository;
    @Mock
    private WbLearningSummaryRepository learningSummaryRepository;

    private LearningSummaryService service;
    private WbShopEntity shop;

    @BeforeEach
    void setUp() {
        service = new LearningSummaryService(shopService, actionOutcomeRepository, learningSummaryRepository);
        WbUserEntity user = WbUserEntity.builder()
                .userId(7L)
                .email("learning@test.com")
                .passwordHash("hash")
                .role(UserRole.ROLE_SELLER)
                .status(UserStatus.ACTIVE)
                .build();
        shop = WbShopEntity.builder()
                .shopId(19L)
                .user(user)
                .name("Learning Shop")
                .status(ShopStatus.ACTIVE)
                .build();
        when(shopService.getShopOrThrow(19L)).thenReturn(shop);
        org.mockito.Mockito.lenient().when(learningSummaryRepository.saveAll(any())).thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void refreshLearningSummary_aggregatesCountsRatesAndDeltaSummary() {
        when(actionOutcomeRepository.findAllByShopIdWithActionPlan(19L)).thenReturn(List.of(
                outcome(ActionType.REFRESH_SYNC, ActionPlanIntent.SYNC_OPERATIONS, ActionPlanRiskLevel.LOW,
                        ActionOutcomeEvaluationResult.SUCCESS,
                        Map.of("deltaOpenCount", 10, "deltaUnits", 5, "riskImproved", true),
                        "2026-03-30T01:00:00Z"),
                outcome(ActionType.REFRESH_SYNC, ActionPlanIntent.SYNC_OPERATIONS, ActionPlanRiskLevel.LOW,
                        ActionOutcomeEvaluationResult.NEGATIVE,
                        Map.of("deltaOpenCount", -2, "deltaUnits", -1, "riskImproved", false),
                        "2026-03-30T02:00:00Z"),
                outcome(ActionType.ACK_RECOMMENDATION, ActionPlanIntent.RECOMMENDATION_MANAGEMENT, ActionPlanRiskLevel.MEDIUM,
                        ActionOutcomeEvaluationResult.INCONCLUSIVE,
                        Map.of(),
                        "2026-03-30T03:00:00Z")
        ));
        when(learningSummaryRepository.findByShop_ShopId(19L)).thenReturn(List.of());

        List<WbLearningSummaryEntity> refreshed = service.refreshLearningSummaryForShop(19L);

        assertEquals(6, refreshed.size());
        WbLearningSummaryEntity actionType = refreshed.stream()
                .filter(summary -> summary.getScopeType() == LearningScopeType.ACTION_TYPE
                        && summary.getScopeKey().equals(ActionType.REFRESH_SYNC.name()))
                .findFirst()
                .orElseThrow();
        assertEquals(1, actionType.getSuccessCount());
        assertEquals(1, actionType.getNegativeCount());
        assertEquals(0, actionType.getInconclusiveCount());
        assertEquals(0.5D, actionType.getSuccessRate());
        assertEquals(0.5D, actionType.getNegativeRate());
        assertEquals(4.0D, actionType.getAvgDeltaSummary().get("avgDeltaOpenCount"));
        assertEquals(2.0D, actionType.getAvgDeltaSummary().get("avgDeltaUnits"));
        assertEquals(0.5D, actionType.getAvgDeltaSummary().get("riskImprovedRate"));

        WbLearningSummaryEntity intent = refreshed.stream()
                .filter(summary -> summary.getScopeType() == LearningScopeType.INTENT
                        && summary.getScopeKey().equals(ActionPlanIntent.RECOMMENDATION_MANAGEMENT.name()))
                .findFirst()
                .orElseThrow();
        assertEquals(1, intent.getInconclusiveCount());
        assertEquals(0.0D, intent.getSuccessRate());
        assertEquals(0.0D, intent.getNegativeRate());
    }

    @Test
    void refreshLearningSummary_deletesStaleRowsWhenNoOutcomesRemain() {
        WbLearningSummaryEntity stale = new WbLearningSummaryEntity();
        stale.setId(1L);
        stale.setShop(shop);
        stale.setScopeType(LearningScopeType.ACTION_TYPE);
        stale.setScopeKey(ActionType.REFRESH_SYNC.name());

        when(actionOutcomeRepository.findAllByShopIdWithActionPlan(19L)).thenReturn(List.of());
        when(learningSummaryRepository.findByShop_ShopId(19L)).thenReturn(List.of(stale));

        List<WbLearningSummaryEntity> refreshed = service.refreshLearningSummaryForShop(19L);

        assertTrue(refreshed.isEmpty());
        verify(learningSummaryRepository).deleteAll(List.of(stale));
        verify(learningSummaryRepository, never()).saveAll(any());
    }

    private WbActionOutcomeEntity outcome(ActionType actionType,
                                          ActionPlanIntent intent,
                                          ActionPlanRiskLevel riskLevel,
                                          ActionOutcomeEvaluationResult result,
                                          Map<String, Object> deltaMetrics,
                                          String evaluatedAt) {
        WbActionPlanEntity actionPlan = new WbActionPlanEntity();
        actionPlan.setShop(shop);
        actionPlan.setActionType(actionType);
        actionPlan.setIntent(intent);
        actionPlan.setRiskLevel(riskLevel);

        WbActionOutcomeEntity outcome = new WbActionOutcomeEntity();
        outcome.setShop(shop);
        outcome.setActionPlan(actionPlan);
        outcome.setActionType(actionType);
        outcome.setBeforeMetrics(Map.of());
        outcome.setAfterMetrics(Map.of());
        outcome.setDeltaMetrics(deltaMetrics);
        outcome.setEvaluationResult(result);
        outcome.setEvaluatedAt(OffsetDateTime.parse(evaluatedAt));
        outcome.setCreatedAt(OffsetDateTime.parse(evaluatedAt));
        return outcome;
    }
}
