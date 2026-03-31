package com.tuandev.wb_agent_be.service;

import com.tuandev.wb_agent_be.domain.entity.ActionOutcomeEvaluationResult;
import com.tuandev.wb_agent_be.domain.entity.ActionOutcomeReevaluationStatus;
import com.tuandev.wb_agent_be.domain.entity.ActionPlanStatus;
import com.tuandev.wb_agent_be.domain.entity.ActionTargetType;
import com.tuandev.wb_agent_be.domain.entity.ActionType;
import com.tuandev.wb_agent_be.domain.entity.ShopStatus;
import com.tuandev.wb_agent_be.domain.entity.WbActionOutcomeEntity;
import com.tuandev.wb_agent_be.domain.entity.WbActionPlanEntity;
import com.tuandev.wb_agent_be.domain.entity.WbShopEntity;
import com.tuandev.wb_agent_be.domain.repository.WbActionOutcomeRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ActionOutcomeServiceTest {

    @Mock
    private ShopService shopService;

    @Mock
    private WbActionOutcomeRepository actionOutcomeRepository;

    @Mock
    private ActionOutcomeMetricsService metricsService;

    @Mock
    private ControlPlaneService controlPlaneService;

    @Mock
    private DurableWorkflowLauncherService durableWorkflowLauncherService;

    @Mock
    private ObjectProvider<DurableWorkflowLauncherService> durableWorkflowLauncherServiceProvider;

    private ActionOutcomeService service;
    private WbActionPlanEntity actionPlan;

    @BeforeEach
    void setUp() {
        service = new ActionOutcomeService(
                shopService,
                actionOutcomeRepository,
                metricsService,
                controlPlaneService,
                durableWorkflowLauncherServiceProvider
        );

        WbShopEntity shop = WbShopEntity.builder()
                .shopId(11L)
                .name("Outcome Shop")
                .status(ShopStatus.ACTIVE)
                .build();

        actionPlan = new WbActionPlanEntity();
        actionPlan.setId(42L);
        actionPlan.setShop(shop);
        actionPlan.setTargetType(ActionTargetType.SHOP);
        actionPlan.setTargetId(shop.getShopId());
        actionPlan.setCreatedAt(OffsetDateTime.parse("2026-03-30T01:00:00Z"));
        actionPlan.setUpdatedAt(OffsetDateTime.parse("2026-03-30T01:00:00Z"));

        lenient().when(actionOutcomeRepository.findByActionPlan_Id(42L)).thenReturn(Optional.empty());
        lenient().when(actionOutcomeRepository.save(any(WbActionOutcomeEntity.class))).thenAnswer(invocation -> {
            WbActionOutcomeEntity outcome = invocation.getArgument(0);
            if (outcome.getId() == null) {
                outcome.setId(501L);
            }
            return outcome;
        });
        lenient().when(controlPlaneService.outcomeReevaluationWindow(ActionType.RUN_AI_ANALYSIS, Duration.ofHours(2)))
                .thenReturn(Duration.ofHours(6));
        lenient().when(controlPlaneService.outcomeReevaluationWindow(ActionType.ACK_RECOMMENDATION, Duration.ofHours(2)))
                .thenReturn(Duration.ofHours(2));
        lenient().when(durableWorkflowLauncherServiceProvider.getObject()).thenReturn(durableWorkflowLauncherService);
    }

    @Test
    void recordExecutableOutcome_marksRefreshSyncSuccessWhenFreshnessImproves() {
        actionPlan.setActionType(ActionType.REFRESH_SYNC);
        actionPlan.setStatus(ActionPlanStatus.EXECUTED);

        ActionOutcomeMetricsService.MeasurementSnapshot before = new ActionOutcomeMetricsService.MeasurementSnapshot(
                null,
                Map.of("sync", Map.of(
                        "cardsStatus", "COMPLETED",
                        "stocksStatus", "COMPLETED",
                        "analyticsStatus", "IN_PROGRESS",
                        "cardsFresh", true,
                        "stocksFresh", true,
                        "analyticsFresh", false,
                        "staleDomains", java.util.List.of("analytics")
                )),
                OffsetDateTime.parse("2026-03-30T01:00:00Z")
        );
        ActionOutcomeMetricsService.MeasurementSnapshot after = new ActionOutcomeMetricsService.MeasurementSnapshot(
                null,
                Map.of("sync", Map.of(
                        "cardsStatus", "COMPLETED",
                        "stocksStatus", "COMPLETED",
                        "analyticsStatus", "COMPLETED",
                        "cardsFresh", true,
                        "stocksFresh", true,
                        "analyticsFresh", true,
                        "staleDomains", java.util.List.of()
                )),
                OffsetDateTime.parse("2026-03-30T01:01:00Z")
        );
        when(metricsService.capture(actionPlan)).thenReturn(after);

        service.recordExecutableOutcome(actionPlan, before);

        ArgumentCaptor<WbActionOutcomeEntity> captor = ArgumentCaptor.forClass(WbActionOutcomeEntity.class);
        org.mockito.Mockito.verify(actionOutcomeRepository).save(captor.capture());
        assertEquals(ActionOutcomeEvaluationResult.SUCCESS, captor.getValue().getEvaluationResult());
        assertTrue(captor.getValue().getDeltaMetrics().containsKey("beforeStaleDomains"));
        assertEquals(ActionOutcomeReevaluationStatus.NONE, captor.getValue().getReevaluationStatus());
        verify(durableWorkflowLauncherService, never()).launchDelayedOutcomeReevaluationWorkflow(any(), any());
    }

    @Test
    void recordExecutableOutcome_marksFailedActionNegative() {
        actionPlan.setActionType(ActionType.REFRESH_SYNC);
        actionPlan.setStatus(ActionPlanStatus.FAILED);
        actionPlan.setFailureReason("sync unavailable");

        ActionOutcomeMetricsService.MeasurementSnapshot before = new ActionOutcomeMetricsService.MeasurementSnapshot(
                null,
                Map.of("sync", Map.of("staleDomains", java.util.List.of("cards"))),
                OffsetDateTime.parse("2026-03-30T01:00:00Z")
        );
        ActionOutcomeMetricsService.MeasurementSnapshot after = new ActionOutcomeMetricsService.MeasurementSnapshot(
                null,
                Map.of("sync", Map.of("staleDomains", java.util.List.of("cards"))),
                OffsetDateTime.parse("2026-03-30T01:01:00Z")
        );
        when(metricsService.capture(actionPlan)).thenReturn(after);

        service.recordExecutableOutcome(actionPlan, before);

        ArgumentCaptor<WbActionOutcomeEntity> captor = ArgumentCaptor.forClass(WbActionOutcomeEntity.class);
        org.mockito.Mockito.verify(actionOutcomeRepository).save(captor.capture());
        assertEquals(ActionOutcomeEvaluationResult.NEGATIVE, captor.getValue().getEvaluationResult());
        assertEquals("sync unavailable", captor.getValue().getEvaluationReason());
    }

    @Test
    void recordExecutableOutcome_marksAiAnalysisNoEffectWhenArtifactsDoNotIncrease() {
        actionPlan.setActionType(ActionType.RUN_AI_ANALYSIS);
        actionPlan.setStatus(ActionPlanStatus.EXECUTED);

        ActionOutcomeMetricsService.MeasurementSnapshot before = new ActionOutcomeMetricsService.MeasurementSnapshot(
                null,
                Map.of("analysis", Map.of("completedAnalysisCount", 2L, "generatedRecommendationCount", 4L)),
                OffsetDateTime.parse("2026-03-30T01:00:00Z")
        );
        ActionOutcomeMetricsService.MeasurementSnapshot after = new ActionOutcomeMetricsService.MeasurementSnapshot(
                null,
                Map.of("analysis", Map.of("completedAnalysisCount", 2L, "generatedRecommendationCount", 4L)),
                OffsetDateTime.parse("2026-03-30T01:01:00Z")
        );
        when(metricsService.capture(actionPlan)).thenReturn(after);

        service.recordExecutableOutcome(actionPlan, before);

        ArgumentCaptor<WbActionOutcomeEntity> captor = ArgumentCaptor.forClass(WbActionOutcomeEntity.class);
        org.mockito.Mockito.verify(actionOutcomeRepository).save(captor.capture());
        assertEquals(ActionOutcomeEvaluationResult.NO_EFFECT, captor.getValue().getEvaluationResult());
        assertEquals(ActionOutcomeReevaluationStatus.PENDING, captor.getValue().getReevaluationStatus());
        assertEquals(OffsetDateTime.parse("2026-03-30T07:01:00Z"), captor.getValue().getReevaluationDueAt());
        verify(durableWorkflowLauncherService).launchDelayedOutcomeReevaluationWorkflow(501L, "scheduled-after-execution");
    }

    @Test
    void recordExecutableOutcome_marksRecommendationAckSuccess() {
        actionPlan.setActionType(ActionType.ACK_RECOMMENDATION);
        actionPlan.setStatus(ActionPlanStatus.EXECUTED);

        ActionOutcomeMetricsService.MeasurementSnapshot before = new ActionOutcomeMetricsService.MeasurementSnapshot(
                null,
                Map.of("recommendations", Map.of("openCount", 4L, "criticalOpenCount", 2L, "targetStatus", "OPEN")),
                OffsetDateTime.parse("2026-03-30T01:00:00Z")
        );
        ActionOutcomeMetricsService.MeasurementSnapshot after = new ActionOutcomeMetricsService.MeasurementSnapshot(
                null,
                Map.of("recommendations", Map.of("openCount", 3L, "criticalOpenCount", 2L, "targetStatus", "ACKNOWLEDGED")),
                OffsetDateTime.parse("2026-03-30T01:01:00Z")
        );
        when(metricsService.capture(actionPlan)).thenReturn(after);

        service.recordExecutableOutcome(actionPlan, before);

        ArgumentCaptor<WbActionOutcomeEntity> captor = ArgumentCaptor.forClass(WbActionOutcomeEntity.class);
        org.mockito.Mockito.verify(actionOutcomeRepository).save(captor.capture());
        assertEquals(ActionOutcomeEvaluationResult.SUCCESS, captor.getValue().getEvaluationResult());
        assertEquals("OPEN", captor.getValue().getDeltaMetrics().get("beforeRecommendationStatus"));
        assertEquals("ACKNOWLEDGED", captor.getValue().getDeltaMetrics().get("afterRecommendationStatus"));
        assertEquals(ActionOutcomeReevaluationStatus.PENDING, captor.getValue().getReevaluationStatus());
        verify(durableWorkflowLauncherService).launchDelayedOutcomeReevaluationWorkflow(501L, "scheduled-after-execution");
    }

    @Test
    void recordPrepareOnlyOutcome_isInconclusiveAndKeepsSingleSnapshot() {
        actionPlan.setActionType(ActionType.PREPARE_LISTING_UPDATE);
        actionPlan.setStatus(ActionPlanStatus.APPROVED);
        actionPlan.setTargetType(ActionTargetType.CARD);
        actionPlan.setTargetId(77L);
        actionPlan.setProposedPayload(Map.of("cardId", 77L, "nmId", 5001L));

        ActionOutcomeMetricsService.MeasurementSnapshot snapshot = new ActionOutcomeMetricsService.MeasurementSnapshot(
                5001L,
                Map.of("target", Map.of("nmId", 5001L)),
                OffsetDateTime.parse("2026-03-30T01:05:00Z")
        );
        when(metricsService.capture(actionPlan)).thenReturn(snapshot);

        service.recordPrepareOnlyOutcome(actionPlan);

        ArgumentCaptor<WbActionOutcomeEntity> captor = ArgumentCaptor.forClass(WbActionOutcomeEntity.class);
        org.mockito.Mockito.verify(actionOutcomeRepository).save(captor.capture());
        assertEquals(ActionOutcomeEvaluationResult.INCONCLUSIVE, captor.getValue().getEvaluationResult());
        assertEquals(5001L, captor.getValue().getNmId());
        assertEquals(Map.of(), captor.getValue().getDeltaMetrics());
        assertEquals(ActionOutcomeReevaluationStatus.NONE, captor.getValue().getReevaluationStatus());
    }

    @Test
    void runDelayedReevaluation_completesAckRecommendationWhenPressureDrops() {
        actionPlan.setActionType(ActionType.ACK_RECOMMENDATION);
        actionPlan.setStatus(ActionPlanStatus.EXECUTED);
        actionPlan.setTargetId(88L);

        WbActionOutcomeEntity outcome = new WbActionOutcomeEntity();
        outcome.setId(700L);
        outcome.setActionPlan(actionPlan);
        outcome.setShop(actionPlan.getShop());
        outcome.setActionType(ActionType.ACK_RECOMMENDATION);
        outcome.setAfterMetrics(Map.of(
                "recommendations", Map.of("openCount", 3L, "criticalOpenCount", 1L, "targetStatus", "ACKNOWLEDGED"),
                "inventory", Map.of("inventoryRiskLevel", "HIGH")
        ));
        outcome.setReevaluationStatus(ActionOutcomeReevaluationStatus.PENDING);
        outcome.setReevaluationDueAt(OffsetDateTime.now().minusMinutes(1));
        when(actionOutcomeRepository.findByIdWithActionPlanAndShop(700L)).thenReturn(Optional.of(outcome));

        ActionOutcomeMetricsService.MeasurementSnapshot delayed = new ActionOutcomeMetricsService.MeasurementSnapshot(
                null,
                Map.of(
                        "recommendations", Map.of("openCount", 1L, "criticalOpenCount", 0L, "targetStatus", "ACKNOWLEDGED"),
                        "inventory", Map.of("inventoryRiskLevel", "LOW")
                ),
                OffsetDateTime.parse("2026-03-30T05:00:00Z")
        );
        when(metricsService.capture(actionPlan)).thenReturn(delayed);

        service.runDelayedReevaluation(700L);

        ArgumentCaptor<WbActionOutcomeEntity> captor = ArgumentCaptor.forClass(WbActionOutcomeEntity.class);
        verify(actionOutcomeRepository).save(captor.capture());
        assertEquals(ActionOutcomeReevaluationStatus.COMPLETED, captor.getValue().getReevaluationStatus());
        assertEquals(ActionOutcomeEvaluationResult.SUCCESS, captor.getValue().getReevaluationResult());
        assertEquals(OffsetDateTime.parse("2026-03-30T05:00:00Z"), captor.getValue().getReevaluationAttemptedAt());
        assertTrue(captor.getValue().getReevaluationDeltaMetrics().containsKey("riskImproved"));
    }

    @Test
    void runDelayedReevaluation_ignoresOutcomeThatIsNoLongerPending() {
        WbActionOutcomeEntity outcome = new WbActionOutcomeEntity();
        outcome.setId(701L);
        outcome.setActionPlan(actionPlan);
        outcome.setShop(actionPlan.getShop());
        outcome.setReevaluationStatus(ActionOutcomeReevaluationStatus.COMPLETED);
        when(actionOutcomeRepository.findByIdWithActionPlanAndShop(701L)).thenReturn(Optional.of(outcome));

        service.runDelayedReevaluation(701L);

        verify(metricsService, never()).capture(any());
        verify(actionOutcomeRepository, never()).save(any(WbActionOutcomeEntity.class));
    }
}
