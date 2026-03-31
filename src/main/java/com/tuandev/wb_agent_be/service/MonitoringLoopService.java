package com.tuandev.wb_agent_be.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tuandev.wb_agent_be.config.MonitoringProperties;
import com.tuandev.wb_agent_be.domain.dto.ai.AiAnalyzeRequest;
import com.tuandev.wb_agent_be.domain.dto.inventory.InventoryRiskResponse;
import com.tuandev.wb_agent_be.domain.dto.monitoring.MonitoringStatusResponse;
import com.tuandev.wb_agent_be.domain.dto.sync.SyncOverviewResponse;
import com.tuandev.wb_agent_be.domain.entity.ActionPlanIntent;
import com.tuandev.wb_agent_be.domain.entity.ActionPlanRiskLevel;
import com.tuandev.wb_agent_be.domain.entity.ActionPlanStatus;
import com.tuandev.wb_agent_be.domain.entity.ActionTargetType;
import com.tuandev.wb_agent_be.domain.entity.ActionType;
import com.tuandev.wb_agent_be.domain.entity.AiAnalysisIntent;
import com.tuandev.wb_agent_be.domain.entity.InventoryRiskLevel;
import com.tuandev.wb_agent_be.domain.entity.InventoryRiskType;
import com.tuandev.wb_agent_be.domain.entity.MonitoringStatus;
import com.tuandev.wb_agent_be.domain.entity.ResearchSourceType;
import com.tuandev.wb_agent_be.domain.entity.RecommendationPriority;
import com.tuandev.wb_agent_be.domain.entity.RecommendationStatus;
import com.tuandev.wb_agent_be.domain.entity.StrategyStatus;
import com.tuandev.wb_agent_be.domain.entity.WbActionPlanEntity;
import com.tuandev.wb_agent_be.domain.entity.WbMonitoringStateEntity;
import com.tuandev.wb_agent_be.domain.entity.WbShopEntity;
import com.tuandev.wb_agent_be.domain.repository.WbActionPlanRepository;
import com.tuandev.wb_agent_be.domain.repository.WbMonitoringStateRepository;
import com.tuandev.wb_agent_be.domain.repository.WbRecommendationRepository;
import com.tuandev.wb_agent_be.domain.repository.WbShopRepository;
import com.tuandev.wb_agent_be.domain.repository.WbStrategyRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.task.TaskExecutor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

@Service
@RequiredArgsConstructor
@Slf4j
public class MonitoringLoopService {

    private final WbShopRepository shopRepository;
    private final ShopService shopService;
    private final WbMonitoringStateRepository monitoringStateRepository;
    private final ShopSyncStateService shopSyncStateService;
    private final ShopSyncOrchestratorService shopSyncOrchestratorService;
    private final InventoryRiskService inventoryRiskService;
    private final WbRecommendationRepository recommendationRepository;
    private final WbStrategyRepository strategyRepository;
    private final CompetitorIntelligenceService competitorIntelligenceService;
    private final ActionPlanService actionPlanService;
    private final StrategyEngineService strategyEngineService;
    private final WbActionPlanRepository actionPlanRepository;
    private final ShopSyncLockService shopSyncLockService;
    private final MonitoringProperties monitoringProperties;
    private final ControlPlaneService controlPlaneService;
    private final ObjectMapper objectMapper;

    @Qualifier("monitoringTaskExecutor")
    private final TaskExecutor monitoringTaskExecutor;

    public MonitoringStatusResponse getStatusForOwner(Long userId, Long shopId) {
        shopService.getOwnedShopOrThrow(userId, shopId);
        return buildStatus(shopId);
    }

    public void enqueueDueMonitoringCycles() {
        OffsetDateTime now = OffsetDateTime.now();
        for (WbShopEntity shop : shopRepository.findAllByStatus(com.tuandev.wb_agent_be.domain.entity.ShopStatus.ACTIVE)) {
            WbMonitoringStateEntity state = monitoringStateRepository.findById(shop.getShopId()).orElse(null);
            if (!isDue(state, now)) {
                continue;
            }
            enqueueMonitoringCycle(shop.getShopId(), "scheduled");
        }
    }

    public boolean enqueueMonitoringCycle(Long shopId, String reason) {
        Optional<String> token = shopSyncLockService.acquireMonitoringLock(shopId);
        if (token.isEmpty()) {
            return false;
        }
        monitoringTaskExecutor.execute(() -> {
            try {
                log.info("Enqueued monitoring cycle for shop {} ({})", shopId, reason);
                runMonitoringCycleUnderLock(shopId);
            } finally {
                shopSyncLockService.releaseMonitoringLock(shopId, token.orElseThrow());
            }
        });
        return true;
    }

    public void runMonitoringCycle(Long shopId) {
        Optional<String> token = shopSyncLockService.acquireMonitoringLock(shopId);
        if (token.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Monitoring is already running for this shop");
        }
        try {
            runMonitoringCycleUnderLock(shopId);
        } finally {
            shopSyncLockService.releaseMonitoringLock(shopId, token.orElseThrow());
        }
    }

    private void runMonitoringCycleUnderLock(Long shopId) {
        WbShopEntity shop = shopService.getShopOrThrow(shopId);
        WbMonitoringStateEntity state = getOrCreateState(shopId);
        OffsetDateTime now = OffsetDateTime.now();
        markRunning(state, now);

        try {
            SyncOverviewResponse syncOverview = shopSyncStateService.buildOverview(shopId);
            List<String> staleDomains = computeStaleDomains(syncOverview);

            OffsetDateTime comparisonSince = state.getLastMonitoredAt() != null
                    ? state.getLastMonitoredAt()
                    : now.minus(monitoringProperties.getCompetitorChangeWindow());

            boolean competitorWasStale = competitorIntelligenceService.isStale(shopId);
            boolean competitorRefreshAllowed = controlPlaneService.isFeatureEnabled(com.tuandev.wb_agent_be.domain.entity.ControlPlaneConfigKey.FEATURE_COMPETITOR_RESEARCH)
                    && controlPlaneService.isResearchSourceAllowed(ResearchSourceType.WB_PUBLIC_PRODUCT_PAGE);
            if (competitorWasStale && competitorRefreshAllowed) {
                competitorIntelligenceService.refreshForShop(shopId);
            }

            long majorCompetitorChangeCount = competitorIntelligenceService.countRecentMajorChanges(shopId, comparisonSince);
            List<String> competitorSummaries = competitorIntelligenceService.listRecentMajorChangeSummaries(shopId, comparisonSince);

            MonitoringSignals currentSignals = loadSignals(shop, staleDomains, competitorWasStale, majorCompetitorChangeCount, competitorSummaries);
            Map<String, Object> previousSummary = state.getLatestSummary() == null ? Map.of() : state.getLatestSummary();
            String currentHash = hashSignals(currentSignals.summary());
            boolean signalChanged = !Objects.equals(currentHash, state.getLastSignalHash());
            boolean cooldownActive = state.getCooldownUntil() != null && state.getCooldownUntil().isAfter(now);

            List<Map<String, Object>> changes = detectChanges(previousSummary, currentSignals);
            List<Map<String, Object>> triggeredActions = new ArrayList<>();
            boolean producedTrigger = false;

            if (!staleDomains.isEmpty()) {
                String scope = determineRefreshScope(staleDomains);
                Map<String, Object> payload = Map.of("scope", scope);
                if (!hasRecentEquivalentAction(shopId, ActionType.REFRESH_SYNC, payload, now)) {
                    WbActionPlanEntity actionPlan = actionPlanService.createAndAutoExecuteSystemActionPlan(
                            shop,
                            ActionPlanIntent.SYNC_OPERATIONS,
                            ActionType.REFRESH_SYNC,
                            ActionTargetType.SHOP,
                            shopId,
                            "Monitoring refresh: " + scope,
                            "Refresh stale shop domains detected by autonomous monitoring.",
                            payload,
                            ActionPlanRiskLevel.LOW
                    );
                    triggeredActions.add(toTriggeredAction("refresh_sync", actionPlan));
                    producedTrigger = true;
                }
            }

            TriggerReason aiReason = determineAiTrigger(previousSummary, currentSignals);
            if (aiReason != TriggerReason.NONE && !cooldownActive) {
                AiAnalyzeRequest request = new AiAnalyzeRequest();
                request.setIntent(aiReason.intent);
                request.setWindowDays(30);
                request.setLimit(5);
                request.setFilters(Map.of());
                Map<String, Object> payload = safeAiPayload(request);
                if (!hasRecentEquivalentAction(shopId, ActionType.RUN_AI_ANALYSIS, payload, now)) {
                    WbActionPlanEntity actionPlan = actionPlanService.createAndAutoExecuteSystemActionPlan(
                            shop,
                            ActionPlanIntent.AI_ANALYSIS,
                            ActionType.RUN_AI_ANALYSIS,
                            ActionTargetType.SHOP,
                            shopId,
                            "Monitoring AI analysis: " + aiReason.intent.name().toLowerCase().replace('_', ' '),
                            aiReason.reason,
                            payload,
                            ActionPlanRiskLevel.MEDIUM
                    );
                    triggeredActions.add(toTriggeredAction("run_ai_analysis", actionPlan));
                    producedTrigger = true;
                }
            }

            boolean hasActiveStrategy = strategyRepository.countByShop_ShopIdAndStatus(shopId, StrategyStatus.ACTIVE) > 0;
            if (signalChanged && !cooldownActive && (!hasActiveStrategy || currentSignals.hasMaterialSignals())) {
                int generatedCount = strategyEngineService.generateStrategiesForShop(shopId).items().size();
                if (generatedCount > 0) {
                    triggeredActions.add(Map.of(
                            "kind", "generate_strategies",
                            "generatedCount", generatedCount,
                            "createdAt", now.toString()
                    ));
                    producedTrigger = true;
                }
            }

            state.setLastMonitoredAt(now);
            state.setLastSignalHash(currentHash);
            state.setStatus(MonitoringStatus.IDLE);
            state.setLatestSummary(currentSignals.summary());
            state.setLatestDetectedSignalChanges(changes);
            state.setLatestTriggeredActions(triggeredActions);
            state.setLastError(null);
            state.setCooldownUntil(producedTrigger
                    ? now.plus(controlPlaneService.monitoringCooldown(monitoringProperties.getCooldown()))
                    : state.getCooldownUntil());
            state.setNextExpectedRunAt(now.plus(monitoringProperties.getScheduler().getFixedDelay()));
            state.setUpdatedAt(now);
            monitoringStateRepository.save(state);
        } catch (Exception ex) {
            log.warn("Monitoring cycle failed for shop {}", shopId, ex);
            markFailed(state, now, ex);
        }
    }

    public MonitoringStatusResponse buildStatus(Long shopId) {
        WbMonitoringStateEntity state = getOrCreateState(shopId);
        SyncOverviewResponse overview = shopSyncStateService.buildOverview(shopId);
        return new MonitoringStatusResponse(
                shopId,
                state.getStatus(),
                format(state.getLastMonitoredAt()),
                format(state.getNextExpectedRunAt()),
                format(state.getCooldownUntil()),
                computeStaleDomains(overview),
                state.getLatestDetectedSignalChanges() == null ? List.of() : state.getLatestDetectedSignalChanges(),
                state.getLatestSummary() == null ? Map.of() : state.getLatestSummary(),
                state.getLatestTriggeredActions() == null ? List.of() : state.getLatestTriggeredActions(),
                overview
        );
    }

    private MonitoringSignals loadSignals(WbShopEntity shop,
                                          List<String> staleDomains,
                                          boolean competitorWasStale,
                                          long recentCompetitorChanges,
                                          List<String> competitorSummaries) {
        List<InventoryRiskResponse> risks = inventoryRiskService.listRisksForShop(
                shop,
                null,
                true,
                com.tuandev.wb_agent_be.domain.dto.inventory.InventoryRiskSort.SCORE_DESC,
                0,
                20
        ).items();
        long criticalInventoryCount = risks.stream()
                .filter(risk -> risk.riskLevel() == InventoryRiskLevel.CRITICAL || risk.riskType() == InventoryRiskType.OUT_OF_STOCK)
                .count();
        long openRecommendationCount = recommendationRepository.countByShop_ShopIdAndStatus(shop.getShopId(), RecommendationStatus.OPEN);
        long criticalRecommendationCount = recommendationRepository.countByShop_ShopIdAndStatusAndPriority(
                shop.getShopId(),
                RecommendationStatus.OPEN,
                RecommendationPriority.CRITICAL
        );
        long activeStrategyCount = strategyRepository.countByShop_ShopIdAndStatus(shop.getShopId(), StrategyStatus.ACTIVE);

        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("criticalInventoryCount", criticalInventoryCount);
        summary.put("openRecommendationCount", openRecommendationCount);
        summary.put("criticalRecommendationCount", criticalRecommendationCount);
        summary.put("activeStrategyCount", activeStrategyCount);
        summary.put("recentCompetitorChangeCount", recentCompetitorChanges);
        summary.put("staleDomains", staleDomains);
        summary.put("competitorWasStale", competitorWasStale);

        return new MonitoringSignals(summary, criticalInventoryCount, openRecommendationCount, criticalRecommendationCount,
                activeStrategyCount, recentCompetitorChanges, competitorSummaries, staleDomains);
    }

    private List<String> computeStaleDomains(SyncOverviewResponse overview) {
        List<String> stale = new ArrayList<>();
        if (overview.cards().stale() || overview.cards().neverSynced()) {
            stale.add("cards");
        }
        if (overview.inventory().stale() || overview.inventory().neverSynced()) {
            stale.add("inventory");
        }
        if (overview.analytics().stale() || overview.analytics().neverSynced()) {
            stale.add("analytics");
        }
        return stale;
    }

    private TriggerReason determineAiTrigger(Map<String, Object> previousSummary, MonitoringSignals currentSignals) {
        long previousCriticalInventory = longValue(previousSummary.get("criticalInventoryCount"));
        long previousOpenRecommendations = longValue(previousSummary.get("openRecommendationCount"));
        long previousCriticalRecommendations = longValue(previousSummary.get("criticalRecommendationCount"));

        if (currentSignals.criticalInventoryCount() > previousCriticalInventory) {
            return new TriggerReason(AiAnalysisIntent.INVENTORY_HEALTH,
                    "Run a fresh inventory-health analysis because critical stock risk increased.");
        }
        if (currentSignals.criticalRecommendationCount() > previousCriticalRecommendations
                || currentSignals.openRecommendationCount() >= previousOpenRecommendations + 3) {
            return new TriggerReason(AiAnalysisIntent.SLOW_MOVERS,
                    "Run a fresh slow-movers analysis because recommendation pressure increased.");
        }
        if (currentSignals.recentCompetitorChangeCount() > 0) {
            return new TriggerReason(AiAnalysisIntent.SLOW_MOVERS,
                    "Run a fresh analysis because competitor movement changed the shop's market pressure.");
        }
        return TriggerReason.NONE;
    }

    private List<Map<String, Object>> detectChanges(Map<String, Object> previousSummary, MonitoringSignals currentSignals) {
        List<Map<String, Object>> changes = new ArrayList<>();
        long previousCriticalInventory = longValue(previousSummary.get("criticalInventoryCount"));
        long previousOpenRecommendations = longValue(previousSummary.get("openRecommendationCount"));
        long previousCriticalRecommendations = longValue(previousSummary.get("criticalRecommendationCount"));
        long previousCompetitorChanges = longValue(previousSummary.get("recentCompetitorChangeCount"));

        if (currentSignals.criticalInventoryCount() > previousCriticalInventory) {
            changes.add(change("inventory", "Critical inventory risk increased"));
        }
        if (currentSignals.criticalRecommendationCount() > previousCriticalRecommendations
                || currentSignals.openRecommendationCount() > previousOpenRecommendations) {
            changes.add(change("recommendations", "Recommendation pressure increased"));
        }
        if (currentSignals.recentCompetitorChangeCount() > previousCompetitorChanges) {
            String summary = currentSignals.recentCompetitorSummaries().isEmpty()
                    ? "Major competitor changes detected"
                    : currentSignals.recentCompetitorSummaries().getFirst();
            changes.add(change("competitor", summary));
        }
        if (!currentSignals.staleDomains().isEmpty()) {
            changes.add(change("freshness", "Some shop domains are stale: " + String.join(", ", currentSignals.staleDomains())));
        }
        return changes;
    }

    private Map<String, Object> change(String type, String summary) {
        return Map.of("type", type, "summary", summary);
    }

    private String determineRefreshScope(List<String> staleDomains) {
        boolean analytics = staleDomains.contains("analytics");
        boolean cardsOrInventory = staleDomains.contains("cards") || staleDomains.contains("inventory");
        if (analytics && cardsOrInventory) {
            return "dashboard";
        }
        if (analytics) {
            return "analytics";
        }
        return "inventory";
    }

    private boolean hasRecentEquivalentAction(Long shopId,
                                              ActionType actionType,
                                              Map<String, Object> payload,
                                              OffsetDateTime now) {
        OffsetDateTime cutoff = now.minus(controlPlaneService.duplicateActionWindow(monitoringProperties.getDuplicateActionWindow()));
        return actionPlanRepository.findAllByShop_ShopIdAndActionTypeAndCreatedAtAfterOrderByCreatedAtDesc(shopId, actionType, cutoff)
                .stream()
                .filter(actionPlan -> actionPlan.getStatus() == ActionPlanStatus.PENDING_APPROVAL
                        || actionPlan.getStatus() == ActionPlanStatus.APPROVED
                        || actionPlan.getStatus() == ActionPlanStatus.EXECUTING
                        || actionPlan.getStatus() == ActionPlanStatus.EXECUTED)
                .anyMatch(actionPlan -> equivalentPayload(actionType, payload, actionPlan.getProposedPayload()));
    }

    private boolean equivalentPayload(ActionType actionType, Map<String, Object> left, Map<String, Object> right) {
        if (actionType == ActionType.REFRESH_SYNC) {
            return Objects.equals(left.get("scope"), right.get("scope"));
        }
        if (actionType == ActionType.RUN_AI_ANALYSIS) {
            return Objects.equals(left.get("intent"), right.get("intent"))
                    && Objects.equals(left.get("windowDays"), right.get("windowDays"))
                    && Objects.equals(left.get("limit"), right.get("limit"));
        }
        return Objects.equals(left, right);
    }

    private Map<String, Object> safeAiPayload(AiAnalyzeRequest request) {
        return Map.of(
                "intent", request.getIntent().name(),
                "windowDays", request.getWindowDays(),
                "limit", request.getLimit(),
                "filters", request.getFilters() == null ? Map.of() : request.getFilters()
        );
    }

    private Map<String, Object> toTriggeredAction(String kind, WbActionPlanEntity actionPlan) {
        return Map.of(
                "kind", kind,
                "actionPlanId", actionPlan.getId(),
                "actionType", actionPlan.getActionType().name(),
                "status", actionPlan.getStatus().name(),
                "createdAt", actionPlan.getCreatedAt().toString()
        );
    }

    private boolean isDue(WbMonitoringStateEntity state, OffsetDateTime now) {
        if (state == null || state.getNextExpectedRunAt() == null) {
            return true;
        }
        return !state.getNextExpectedRunAt().isAfter(now);
    }

    @Transactional
    protected WbMonitoringStateEntity getOrCreateState(Long shopId) {
        return monitoringStateRepository.findById(shopId)
                .orElseGet(() -> {
                    WbMonitoringStateEntity state = new WbMonitoringStateEntity();
                    OffsetDateTime now = OffsetDateTime.now();
                    state.setShopId(shopId);
                    state.setStatus(MonitoringStatus.IDLE);
                    state.setLatestSummary(Map.of());
                    state.setLatestDetectedSignalChanges(List.of());
                    state.setLatestTriggeredActions(List.of());
                    state.setNextExpectedRunAt(now);
                    state.setUpdatedAt(now);
                    return monitoringStateRepository.save(state);
                });
    }

    private void markRunning(WbMonitoringStateEntity state, OffsetDateTime now) {
        state.setStatus(MonitoringStatus.RUNNING);
        state.setLastError(null);
        state.setUpdatedAt(now);
        monitoringStateRepository.save(state);
    }

    private void markFailed(WbMonitoringStateEntity state, OffsetDateTime now, Exception ex) {
        state.setStatus(MonitoringStatus.FAILED);
        state.setLastMonitoredAt(now);
        state.setLastError(sanitize(ex.getMessage()));
        state.setNextExpectedRunAt(now.plus(monitoringProperties.getScheduler().getFailureBackoff()));
        state.setUpdatedAt(now);
        monitoringStateRepository.save(state);
    }

    private String hashSignals(Map<String, Object> summary) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(objectMapper.writeValueAsString(summary).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Failed to serialize monitoring summary", ex);
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to hash monitoring summary", ex);
        }
    }

    private String sanitize(String message) {
        if (message == null || message.isBlank()) {
            return "Monitoring cycle failed";
        }
        String normalized = message.replaceAll("[\\r\\n\\t]+", " ").trim();
        return normalized.length() > 1000 ? normalized.substring(0, 1000) : normalized;
    }

    private String format(OffsetDateTime value) {
        return value == null ? null : value.toString();
    }

    private long longValue(Object value) {
        if (value instanceof Number number) {
            return number.longValue();
        }
        return 0L;
    }

    private record MonitoringSignals(
            Map<String, Object> summary,
            long criticalInventoryCount,
            long openRecommendationCount,
            long criticalRecommendationCount,
            long activeStrategyCount,
            long recentCompetitorChangeCount,
            List<String> recentCompetitorSummaries,
            List<String> staleDomains
    ) {
        boolean hasMaterialSignals() {
            return criticalInventoryCount > 0
                    || criticalRecommendationCount > 0
                    || recentCompetitorChangeCount > 0
                    || activeStrategyCount == 0;
        }
    }

    private record TriggerReason(AiAnalysisIntent intent, String reason) {
        private static final TriggerReason NONE = new TriggerReason(null, null);
    }
}
