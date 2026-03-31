package com.tuandev.wb_agent_be.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tuandev.wb_agent_be.config.MonitoringProperties;
import com.tuandev.wb_agent_be.domain.dto.inventory.InventoryRiskListResponse;
import com.tuandev.wb_agent_be.domain.dto.inventory.InventoryRiskResponse;
import com.tuandev.wb_agent_be.domain.dto.inventory.InventoryRiskSort;
import com.tuandev.wb_agent_be.domain.dto.sync.SyncOverviewResponse;
import com.tuandev.wb_agent_be.domain.entity.ActionPlanIntent;
import com.tuandev.wb_agent_be.domain.entity.ActionPlanRiskLevel;
import com.tuandev.wb_agent_be.domain.entity.ActionPlanSourceType;
import com.tuandev.wb_agent_be.domain.entity.ActionPlanStatus;
import com.tuandev.wb_agent_be.domain.entity.ActionTargetType;
import com.tuandev.wb_agent_be.domain.entity.ActionType;
import com.tuandev.wb_agent_be.domain.entity.AiAnalysisIntent;
import com.tuandev.wb_agent_be.domain.entity.ControlPlaneConfigKey;
import com.tuandev.wb_agent_be.domain.entity.InventoryRiskLevel;
import com.tuandev.wb_agent_be.domain.entity.InventoryRiskType;
import com.tuandev.wb_agent_be.domain.entity.MonitoringStatus;
import com.tuandev.wb_agent_be.domain.entity.RecommendationPriority;
import com.tuandev.wb_agent_be.domain.entity.RecommendationStatus;
import com.tuandev.wb_agent_be.domain.entity.ResearchSourceType;
import com.tuandev.wb_agent_be.domain.entity.ShopStatus;
import com.tuandev.wb_agent_be.domain.entity.StrategyStatus;
import com.tuandev.wb_agent_be.domain.entity.SyncStatus;
import com.tuandev.wb_agent_be.domain.entity.WbActionPlanEntity;
import com.tuandev.wb_agent_be.domain.entity.WbMonitoringStateEntity;
import com.tuandev.wb_agent_be.domain.entity.WbShopEntity;
import com.tuandev.wb_agent_be.domain.repository.WbActionPlanRepository;
import com.tuandev.wb_agent_be.domain.repository.WbMonitoringStateRepository;
import com.tuandev.wb_agent_be.domain.repository.WbRecommendationRepository;
import com.tuandev.wb_agent_be.domain.repository.WbShopRepository;
import com.tuandev.wb_agent_be.domain.repository.WbStrategyRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.task.TaskExecutor;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.Mockito.lenient;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MonitoringLoopServiceTest {

    @Mock
    private WbShopRepository shopRepository;
    @Mock
    private ShopService shopService;
    @Mock
    private WbMonitoringStateRepository monitoringStateRepository;
    @Mock
    private ShopSyncStateService shopSyncStateService;
    @Mock
    private ShopSyncOrchestratorService shopSyncOrchestratorService;
    @Mock
    private InventoryRiskService inventoryRiskService;
    @Mock
    private WbRecommendationRepository recommendationRepository;
    @Mock
    private WbStrategyRepository strategyRepository;
    @Mock
    private CompetitorIntelligenceService competitorIntelligenceService;
    @Mock
    private ActionPlanService actionPlanService;
    @Mock
    private StrategyEngineService strategyEngineService;
    @Mock
    private WbActionPlanRepository actionPlanRepository;
    @Mock
    private ShopSyncLockService shopSyncLockService;
    @Mock
    private ControlPlaneService controlPlaneService;
    @Mock
    private TaskExecutor monitoringTaskExecutor;

    private MonitoringLoopService service;
    private WbShopEntity shop;
    private MonitoringProperties properties;

    @BeforeEach
    void setUp() {
        properties = new MonitoringProperties();
        properties.getScheduler().setFixedDelay(Duration.ofMinutes(5));
        properties.getScheduler().setFailureBackoff(Duration.ofMinutes(5));
        properties.setCooldown(Duration.ofMinutes(30));
        properties.setDuplicateActionWindow(Duration.ofMinutes(15));
        properties.setCompetitorChangeWindow(Duration.ofHours(6));

        service = new MonitoringLoopService(
                shopRepository,
                shopService,
                monitoringStateRepository,
                shopSyncStateService,
                shopSyncOrchestratorService,
                inventoryRiskService,
                recommendationRepository,
                strategyRepository,
                competitorIntelligenceService,
                actionPlanService,
                strategyEngineService,
                actionPlanRepository,
                shopSyncLockService,
                properties,
                controlPlaneService,
                new ObjectMapper(),
                monitoringTaskExecutor
        );

        shop = WbShopEntity.builder()
                .shopId(7L)
                .name("Monitored Shop")
                .status(ShopStatus.ACTIVE)
                .build();

        lenient().when(shopService.getShopOrThrow(7L)).thenReturn(shop);
        lenient().when(monitoringStateRepository.save(any(WbMonitoringStateEntity.class))).thenAnswer(invocation -> invocation.getArgument(0));
        lenient().when(shopSyncLockService.acquireMonitoringLock(7L)).thenReturn(Optional.of("token"));
        lenient().when(shopSyncLockService.acquireMonitoringLock(8L)).thenReturn(Optional.of("token-8"));
        lenient().doAnswer(invocation -> {
            Runnable runnable = invocation.getArgument(0);
            runnable.run();
            return null;
        }).when(monitoringTaskExecutor).execute(any(Runnable.class));
        lenient().when(recommendationRepository.countByShop_ShopIdAndStatus(anyLong(), eq(RecommendationStatus.OPEN))).thenReturn(0L);
        lenient().when(recommendationRepository.countByShop_ShopIdAndStatusAndPriority(anyLong(), eq(RecommendationStatus.OPEN), eq(RecommendationPriority.CRITICAL))).thenReturn(0L);
        lenient().when(strategyRepository.countByShop_ShopIdAndStatus(anyLong(), eq(StrategyStatus.ACTIVE))).thenReturn(1L);
        lenient().when(competitorIntelligenceService.isStale(7L)).thenReturn(false);
        lenient().when(competitorIntelligenceService.countRecentMajorChanges(anyLong(), any())).thenReturn(0L);
        lenient().when(competitorIntelligenceService.listRecentMajorChangeSummaries(anyLong(), any())).thenReturn(List.of());
        lenient().when(controlPlaneService.monitoringCooldown(properties.getCooldown())).thenReturn(properties.getCooldown());
        lenient().when(controlPlaneService.duplicateActionWindow(properties.getDuplicateActionWindow())).thenReturn(properties.getDuplicateActionWindow());
        lenient().when(controlPlaneService.isFeatureEnabled(ControlPlaneConfigKey.FEATURE_COMPETITOR_RESEARCH)).thenReturn(true);
        lenient().when(controlPlaneService.isResearchSourceAllowed(ResearchSourceType.WB_PUBLIC_PRODUCT_PAGE)).thenReturn(true);
        lenient().when(actionPlanRepository.findAllByShop_ShopIdAndActionTypeAndCreatedAtAfterOrderByCreatedAtDesc(anyLong(), any(), any())).thenReturn(List.of());
        lenient().when(inventoryRiskService.listRisksForShop(eq(shop), any(), eq(true), eq(InventoryRiskSort.SCORE_DESC), eq(0), eq(20)))
                .thenReturn(new InventoryRiskListResponse(List.of(), 0, 20, 0, 0, InventoryRiskSort.SCORE_DESC));
        lenient().when(strategyEngineService.generateStrategiesForShop(7L)).thenReturn(new com.tuandev.wb_agent_be.domain.dto.strategy.StrategyListResponse(List.of()));
    }

    @Test
    void enqueueDueMonitoringCycles_queuesOnlyDueActiveShops() {
        WbShopEntity futureShop = WbShopEntity.builder().shopId(8L).name("Future").status(ShopStatus.ACTIVE).build();
        WbMonitoringStateEntity due = state(OffsetDateTime.now().minusMinutes(1), Map.of(), "due");
        WbMonitoringStateEntity future = state(OffsetDateTime.now().plusMinutes(10), Map.of(), "future");

        MonitoringLoopService spyService = spy(service);
        doReturn(true).when(spyService).enqueueMonitoringCycle(7L, "scheduled");

        when(shopRepository.findAllByStatus(ShopStatus.ACTIVE)).thenReturn(List.of(shop, futureShop));
        when(monitoringStateRepository.findById(7L)).thenReturn(Optional.of(due));
        when(monitoringStateRepository.findById(8L)).thenReturn(Optional.of(future));

        spyService.enqueueDueMonitoringCycles();

        verify(spyService).enqueueMonitoringCycle(7L, "scheduled");
        verify(spyService, never()).enqueueMonitoringCycle(8L, "scheduled");
    }

    @Test
    void runMonitoringCycle_staleDomainsTriggerSafeRefreshAction() {
        Map<String, Object> summary = Map.of(
                "criticalInventoryCount", 0,
                "openRecommendationCount", 0,
                "criticalRecommendationCount", 0,
                "activeStrategyCount", 1,
                "recentCompetitorChangeCount", 0,
                "staleDomains", List.of("cards"),
                "competitorWasStale", false
        );
        WbMonitoringStateEntity state = state(OffsetDateTime.now().minusMinutes(5), summary, signalHash(summary));
        when(monitoringStateRepository.findById(7L)).thenReturn(Optional.of(state));
        when(shopSyncStateService.buildOverview(7L)).thenReturn(syncOverview(true, false, false));

        WbActionPlanEntity executed = executedActionPlan(ActionType.REFRESH_SYNC, Map.of("scope", "inventory"));
        when(actionPlanService.createAndAutoExecuteSystemActionPlan(
                eq(shop),
                eq(ActionPlanIntent.SYNC_OPERATIONS),
                eq(ActionType.REFRESH_SYNC),
                eq(ActionTargetType.SHOP),
                eq(7L),
                eq("Monitoring refresh: inventory"),
                any(),
                eq(Map.of("scope", "inventory")),
                eq(ActionPlanRiskLevel.LOW)
        )).thenReturn(executed);

        service.runMonitoringCycle(7L);

        verify(actionPlanService).createAndAutoExecuteSystemActionPlan(
                eq(shop),
                eq(ActionPlanIntent.SYNC_OPERATIONS),
                eq(ActionType.REFRESH_SYNC),
                eq(ActionTargetType.SHOP),
                eq(7L),
                eq("Monitoring refresh: inventory"),
                any(),
                eq(Map.of("scope", "inventory")),
                eq(ActionPlanRiskLevel.LOW)
        );
        assertEquals(MonitoringStatus.IDLE, state.getStatus());
        assertFalse(state.getLatestTriggeredActions().isEmpty());
    }

    @Test
    void runMonitoringCycle_newCriticalInventoryRiskTriggersAiFollowUp() {
        Map<String, Object> previousSummary = Map.of(
                "criticalInventoryCount", 0,
                "openRecommendationCount", 0,
                "criticalRecommendationCount", 0,
                "activeStrategyCount", 1,
                "recentCompetitorChangeCount", 0,
                "staleDomains", List.of(),
                "competitorWasStale", false
        );
        WbMonitoringStateEntity state = state(OffsetDateTime.now().minusHours(1), previousSummary, signalHash(previousSummary));
        when(monitoringStateRepository.findById(7L)).thenReturn(Optional.of(state));
        when(shopSyncStateService.buildOverview(7L)).thenReturn(syncOverview(false, false, false));
        when(inventoryRiskService.listRisksForShop(eq(shop), any(), eq(true), eq(InventoryRiskSort.SCORE_DESC), eq(0), eq(20)))
                .thenReturn(new InventoryRiskListResponse(
                        List.of(new InventoryRiskResponse(1L, 1001L, "Risky", true, InventoryRiskType.OUT_OF_STOCK,
                                InventoryRiskLevel.CRITICAL, 100, "reason", "action", OffsetDateTime.now().toString(), Map.of())),
                        0, 20, 1, 1, InventoryRiskSort.SCORE_DESC
                ));

        WbActionPlanEntity aiAction = executedActionPlan(ActionType.RUN_AI_ANALYSIS, Map.of(
                "intent", "INVENTORY_HEALTH",
                "windowDays", 30,
                "limit", 5,
                "filters", Map.of()
        ));
        when(actionPlanService.createAndAutoExecuteSystemActionPlan(
                eq(shop),
                eq(ActionPlanIntent.AI_ANALYSIS),
                eq(ActionType.RUN_AI_ANALYSIS),
                eq(ActionTargetType.SHOP),
                eq(7L),
                any(),
                any(),
                eq(Map.of("intent", "INVENTORY_HEALTH", "windowDays", 30, "limit", 5, "filters", Map.of())),
                eq(ActionPlanRiskLevel.MEDIUM)
        )).thenReturn(aiAction);

        service.runMonitoringCycle(7L);

        verify(actionPlanService).createAndAutoExecuteSystemActionPlan(
                eq(shop),
                eq(ActionPlanIntent.AI_ANALYSIS),
                eq(ActionType.RUN_AI_ANALYSIS),
                eq(ActionTargetType.SHOP),
                eq(7L),
                any(),
                any(),
                eq(Map.of("intent", "INVENTORY_HEALTH", "windowDays", 30, "limit", 5, "filters", Map.of())),
                eq(ActionPlanRiskLevel.MEDIUM)
        );
    }

    @Test
    void runMonitoringCycle_cooldownSuppressesAiAndStrategySpam() {
        Map<String, Object> previousSummary = Map.of(
                "criticalInventoryCount", 0,
                "openRecommendationCount", 0,
                "criticalRecommendationCount", 0,
                "activeStrategyCount", 1,
                "recentCompetitorChangeCount", 0,
                "staleDomains", List.of(),
                "competitorWasStale", false
        );
        WbMonitoringStateEntity state = state(OffsetDateTime.now().minusMinutes(5), previousSummary, signalHash(previousSummary));
        state.setCooldownUntil(OffsetDateTime.now().plusMinutes(10));
        when(monitoringStateRepository.findById(7L)).thenReturn(Optional.of(state));
        when(shopSyncStateService.buildOverview(7L)).thenReturn(syncOverview(false, false, false));
        when(recommendationRepository.countByShop_ShopIdAndStatus(7L, RecommendationStatus.OPEN)).thenReturn(4L);
        when(recommendationRepository.countByShop_ShopIdAndStatusAndPriority(7L, RecommendationStatus.OPEN, RecommendationPriority.CRITICAL)).thenReturn(2L);

        service.runMonitoringCycle(7L);

        verify(actionPlanService, never()).createAndAutoExecuteSystemActionPlan(
                eq(shop),
                eq(ActionPlanIntent.AI_ANALYSIS),
                eq(ActionType.RUN_AI_ANALYSIS),
                eq(ActionTargetType.SHOP),
                eq(7L),
                any(),
                any(),
                any(),
                eq(ActionPlanRiskLevel.MEDIUM)
        );
        verify(strategyEngineService, never()).generateStrategiesForShop(7L);
    }

    @Test
    void runMonitoringCycle_recentEquivalentRefreshSuppressesDuplicates() {
        Map<String, Object> summary = Map.of(
                "criticalInventoryCount", 0,
                "openRecommendationCount", 0,
                "criticalRecommendationCount", 0,
                "activeStrategyCount", 1,
                "recentCompetitorChangeCount", 0,
                "staleDomains", List.of("cards"),
                "competitorWasStale", false
        );
        WbMonitoringStateEntity state = state(OffsetDateTime.now().minusMinutes(5), summary, signalHash(summary));
        when(monitoringStateRepository.findById(7L)).thenReturn(Optional.of(state));
        when(shopSyncStateService.buildOverview(7L)).thenReturn(syncOverview(true, false, false));
        when(actionPlanRepository.findAllByShop_ShopIdAndActionTypeAndCreatedAtAfterOrderByCreatedAtDesc(eq(7L), eq(ActionType.REFRESH_SYNC), any()))
                .thenReturn(List.of(executedActionPlan(ActionType.REFRESH_SYNC, Map.of("scope", "inventory"))));

        service.runMonitoringCycle(7L);

        verify(actionPlanService, never()).createAndAutoExecuteSystemActionPlan(
                eq(shop),
                eq(ActionPlanIntent.SYNC_OPERATIONS),
                eq(ActionType.REFRESH_SYNC),
                eq(ActionTargetType.SHOP),
                eq(7L),
                any(),
                any(),
                any(),
                eq(ActionPlanRiskLevel.LOW)
        );
    }

    private WbMonitoringStateEntity state(OffsetDateTime nextExpectedRunAt, Map<String, Object> summary, String hash) {
        WbMonitoringStateEntity state = new WbMonitoringStateEntity();
        state.setShopId(7L);
        state.setStatus(MonitoringStatus.IDLE);
        state.setLastMonitoredAt(OffsetDateTime.now().minusHours(1));
        state.setNextExpectedRunAt(nextExpectedRunAt);
        state.setLastSignalHash(hash);
        state.setLatestSummary(summary);
        state.setLatestDetectedSignalChanges(List.of());
        state.setLatestTriggeredActions(List.of());
        state.setUpdatedAt(OffsetDateTime.now().minusHours(1));
        return state;
    }

    private SyncOverviewResponse syncOverview(boolean cardsStale, boolean inventoryStale, boolean analyticsStale) {
        return new SyncOverviewResponse(
                7L,
                true,
                "Initial sync complete",
                detail("cards", cardsStale),
                detail("inventory", inventoryStale),
                detail("analytics", analyticsStale)
        );
    }

    private SyncOverviewResponse.SyncDetail detail(String name, boolean stale) {
        return new SyncOverviewResponse.SyncDetail(
                name,
                SyncStatus.COMPLETED,
                OffsetDateTime.now().minusHours(1).toString(),
                OffsetDateTime.now().minusHours(1).toString(),
                OffsetDateTime.now().plusMinutes(10).toString(),
                OffsetDateTime.now().minusMinutes(1).toString(),
                0,
                stale,
                false,
                false
        );
    }

    private WbActionPlanEntity executedActionPlan(ActionType actionType, Map<String, Object> payload) {
        WbActionPlanEntity entity = new WbActionPlanEntity();
        entity.setId(99L);
        entity.setShop(shop);
        entity.setSourceType(ActionPlanSourceType.SYSTEM);
        entity.setIntent(ActionPlanIntent.SYNC_OPERATIONS);
        entity.setActionType(actionType);
        entity.setTargetType(ActionTargetType.SHOP);
        entity.setTargetId(shop.getShopId());
        entity.setTitle("auto");
        entity.setReasonSummary("reason");
        entity.setProposedPayload(payload);
        entity.setRiskLevel(ActionPlanRiskLevel.LOW);
        entity.setStatus(ActionPlanStatus.EXECUTED);
        entity.setCreatedAt(OffsetDateTime.now());
        entity.setUpdatedAt(OffsetDateTime.now());
        entity.setApprovedAt(OffsetDateTime.now());
        entity.setExecutedAt(OffsetDateTime.now());
        return entity;
    }

    private String signalHash(Map<String, Object> summary) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(new ObjectMapper().writeValueAsString(summary).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }
}
