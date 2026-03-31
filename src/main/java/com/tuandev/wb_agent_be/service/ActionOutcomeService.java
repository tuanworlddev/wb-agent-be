package com.tuandev.wb_agent_be.service;

import com.tuandev.wb_agent_be.domain.dto.outcome.ActionOutcomeListResponse;
import com.tuandev.wb_agent_be.domain.dto.outcome.ActionOutcomeResponse;
import com.tuandev.wb_agent_be.domain.entity.ActionOutcomeEvaluationResult;
import com.tuandev.wb_agent_be.domain.entity.ActionOutcomeReevaluationStatus;
import com.tuandev.wb_agent_be.domain.entity.ActionPlanStatus;
import com.tuandev.wb_agent_be.domain.entity.ActionType;
import com.tuandev.wb_agent_be.domain.entity.RecommendationStatus;
import com.tuandev.wb_agent_be.domain.entity.WbActionOutcomeEntity;
import com.tuandev.wb_agent_be.domain.entity.WbActionPlanEntity;
import com.tuandev.wb_agent_be.domain.repository.WbActionOutcomeRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class ActionOutcomeService {

    private final ShopService shopService;
    private final WbActionOutcomeRepository actionOutcomeRepository;
    private final ActionOutcomeMetricsService metricsService;
    private final ControlPlaneService controlPlaneService;
    private final ObjectProvider<DurableWorkflowLauncherService> durableWorkflowLauncherServiceProvider;

    ActionOutcomeMetricsService.MeasurementSnapshot captureBefore(WbActionPlanEntity actionPlan) {
        if (!supportsOutcome(actionPlan.getActionType())) {
            return null;
        }
        return metricsService.capture(actionPlan);
    }

    @Transactional
    public void recordExecutableOutcome(WbActionPlanEntity actionPlan,
                                        ActionOutcomeMetricsService.MeasurementSnapshot beforeSnapshot) {
        if (!supportsOutcome(actionPlan.getActionType()) || beforeSnapshot == null) {
            return;
        }

        ActionOutcomeMetricsService.MeasurementSnapshot afterSnapshot = metricsService.capture(actionPlan);
        Map<String, Object> deltaMetrics = computeDelta(actionPlan.getActionType(), beforeSnapshot.metrics(), afterSnapshot.metrics());
        Evaluation evaluation = evaluateExecutable(actionPlan, beforeSnapshot.metrics(), afterSnapshot.metrics(), deltaMetrics);

        WbActionOutcomeEntity outcome = actionOutcomeRepository.findByActionPlan_Id(actionPlan.getId())
                .orElseGet(WbActionOutcomeEntity::new);
        outcome.setActionPlan(actionPlan);
        outcome.setShop(actionPlan.getShop());
        outcome.setNmId(beforeSnapshot.nmId() != null ? beforeSnapshot.nmId() : afterSnapshot.nmId());
        outcome.setActionType(actionPlan.getActionType());
        outcome.setBeforeMetrics(beforeSnapshot.metrics());
        outcome.setAfterMetrics(afterSnapshot.metrics());
        outcome.setDeltaMetrics(deltaMetrics);
        outcome.setEvaluationResult(evaluation.result());
        outcome.setEvaluationReason(evaluation.reason());
        outcome.setMeasuredFrom(beforeSnapshot.measuredAt());
        outcome.setMeasuredTo(afterSnapshot.measuredAt());
        outcome.setEvaluatedAt(afterSnapshot.measuredAt());
        applyDelayedReevaluationScheduling(outcome, actionPlan, afterSnapshot.measuredAt());
        if (outcome.getCreatedAt() == null) {
            outcome.setCreatedAt(beforeSnapshot.measuredAt());
        }
        WbActionOutcomeEntity saved = actionOutcomeRepository.save(outcome);
        if (saved.getReevaluationStatus() == ActionOutcomeReevaluationStatus.PENDING) {
            durableWorkflowLauncherServiceProvider.getObject()
                    .launchDelayedOutcomeReevaluationWorkflow(saved.getId(), "scheduled-after-execution");
        }
    }

    @Transactional
    public void recordPrepareOnlyOutcome(WbActionPlanEntity actionPlan) {
        if (!supportsOutcome(actionPlan.getActionType())
                || actionPlan.getActionType() == ActionType.PREPARE_REPLY_DRAFT) {
            return;
        }

        ActionOutcomeMetricsService.MeasurementSnapshot snapshot = metricsService.capture(actionPlan);
        WbActionOutcomeEntity outcome = actionOutcomeRepository.findByActionPlan_Id(actionPlan.getId())
                .orElseGet(WbActionOutcomeEntity::new);
        outcome.setActionPlan(actionPlan);
        outcome.setShop(actionPlan.getShop());
        outcome.setNmId(snapshot.nmId());
        outcome.setActionType(actionPlan.getActionType());
        outcome.setBeforeMetrics(snapshot.metrics());
        outcome.setAfterMetrics(snapshot.metrics());
        outcome.setDeltaMetrics(Map.of());
        outcome.setEvaluationResult(ActionOutcomeEvaluationResult.INCONCLUSIVE);
        outcome.setEvaluationReason("This action prepared work only and did not execute an external change yet.");
        outcome.setMeasuredFrom(snapshot.measuredAt());
        outcome.setMeasuredTo(snapshot.measuredAt());
        outcome.setEvaluatedAt(snapshot.measuredAt());
        clearReevaluation(outcome, ActionOutcomeReevaluationStatus.NONE);
        if (outcome.getCreatedAt() == null) {
            outcome.setCreatedAt(snapshot.measuredAt());
        }
        actionOutcomeRepository.save(outcome);
    }

    @Transactional(readOnly = true)
    public OffsetDateTime resolveReevaluationDueAt(Long outcomeId) {
        WbActionOutcomeEntity outcome = actionOutcomeRepository.findById(outcomeId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Action outcome not found"));
        return outcome.getReevaluationDueAt();
    }

    @Transactional
    public void runDelayedReevaluation(Long outcomeId) {
        WbActionOutcomeEntity outcome = actionOutcomeRepository.findByIdWithActionPlanAndShop(outcomeId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Action outcome not found"));
        if (outcome.getReevaluationStatus() != ActionOutcomeReevaluationStatus.PENDING) {
            return;
        }

        OffsetDateTime now = OffsetDateTime.now();
        if (outcome.getReevaluationDueAt() != null && outcome.getReevaluationDueAt().isAfter(now)) {
            return;
        }

        try {
            ActionOutcomeMetricsService.MeasurementSnapshot delayedSnapshot = metricsService.capture(outcome.getActionPlan());
            Map<String, Object> baselineAfter = safeMap(outcome.getAfterMetrics());
            Map<String, Object> reevaluationMetrics = delayedSnapshot.metrics();
            Map<String, Object> reevaluationDeltaMetrics = computeDelta(
                    outcome.getActionType(),
                    baselineAfter,
                    reevaluationMetrics
            );
            Evaluation delayedEvaluation = evaluateDelayed(
                    outcome.getActionType(),
                    baselineAfter,
                    reevaluationMetrics,
                    reevaluationDeltaMetrics
            );

            outcome.setReevaluationAttemptedAt(delayedSnapshot.measuredAt());
            outcome.setReevaluationStatus(ActionOutcomeReevaluationStatus.COMPLETED);
            outcome.setReevaluationResult(delayedEvaluation.result());
            outcome.setReevaluationReason(delayedEvaluation.reason());
            outcome.setReevaluationMetrics(reevaluationMetrics);
            outcome.setReevaluationDeltaMetrics(reevaluationDeltaMetrics);
            actionOutcomeRepository.save(outcome);
        } catch (RuntimeException ex) {
            outcome.setReevaluationAttemptedAt(now);
            outcome.setReevaluationStatus(ActionOutcomeReevaluationStatus.FAILED);
            outcome.setReevaluationReason(sanitizeReason(ex.getMessage(), "Delayed reevaluation failed."));
            actionOutcomeRepository.save(outcome);
            throw ex;
        }
    }

    @Transactional(readOnly = true)
    public ActionOutcomeListResponse listOutcomes(Long userId,
                                                  Long shopId,
                                                  Long actionPlanId,
                                                  ActionType actionType,
                                                  ActionOutcomeEvaluationResult evaluationResult,
                                                  LocalDate dateFrom,
                                                  LocalDate dateTo,
                                                  int page,
                                                  int size) {
        shopService.getOwnedShopOrThrow(userId, shopId);

        int normalizedPage = Math.max(page, 0);
        int normalizedSize = Math.min(Math.max(size, 1), 100);
        OffsetDateTime fromTs = toCreatedFrom(dateFrom);
        OffsetDateTime toTs = toCreatedTo(dateTo);

        List<ActionOutcomeResponse> filtered = actionOutcomeRepository.findByShop_ShopId(shopId).stream()
                .filter(outcome -> actionPlanId == null || outcome.getActionPlan().getId().equals(actionPlanId))
                .filter(outcome -> actionType == null || outcome.getActionType() == actionType)
                .filter(outcome -> evaluationResult == null || outcome.getEvaluationResult() == evaluationResult)
                .filter(outcome -> fromTs == null || !outcome.getCreatedAt().isBefore(fromTs))
                .filter(outcome -> toTs == null || !outcome.getCreatedAt().isAfter(toTs))
                .sorted((left, right) -> right.getCreatedAt().compareTo(left.getCreatedAt()))
                .map(this::toResponse)
                .toList();

        int fromIndex = Math.min(normalizedPage * normalizedSize, filtered.size());
        int toIndex = Math.min(fromIndex + normalizedSize, filtered.size());
        int totalPages = filtered.isEmpty() ? 0 : (int) Math.ceil((double) filtered.size() / normalizedSize);

        return new ActionOutcomeListResponse(
                filtered.subList(fromIndex, toIndex),
                normalizedPage,
                normalizedSize,
                filtered.size(),
                totalPages
        );
    }

    @Transactional(readOnly = true)
    public ActionOutcomeResponse getOutcome(Long userId, Long shopId, Long outcomeId) {
        shopService.getOwnedShopOrThrow(userId, shopId);
        WbActionOutcomeEntity outcome = actionOutcomeRepository.findByIdAndShop_ShopId(outcomeId, shopId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Action outcome not found"));
        return toResponse(outcome);
    }

    ActionOutcomeResponse toResponse(WbActionOutcomeEntity outcome) {
        return new ActionOutcomeResponse(
                outcome.getId(),
                outcome.getActionPlan().getId(),
                outcome.getShop().getShopId(),
                outcome.getNmId(),
                outcome.getActionType(),
                safeMap(outcome.getBeforeMetrics()),
                safeMap(outcome.getAfterMetrics()),
                safeMap(outcome.getDeltaMetrics()),
                outcome.getEvaluationResult(),
                outcome.getEvaluationReason(),
                format(outcome.getMeasuredFrom()),
                format(outcome.getMeasuredTo()),
                format(outcome.getEvaluatedAt()),
                format(outcome.getReevaluationDueAt()),
                outcome.getReevaluationStatus(),
                format(outcome.getReevaluationAttemptedAt()),
                outcome.getReevaluationResult(),
                outcome.getReevaluationReason(),
                safeMap(outcome.getReevaluationMetrics()),
                safeMap(outcome.getReevaluationDeltaMetrics()),
                format(outcome.getCreatedAt())
        );
    }

    private boolean supportsOutcome(ActionType actionType) {
        return actionType == ActionType.REFRESH_SYNC
                || actionType == ActionType.RUN_AI_ANALYSIS
                || actionType == ActionType.ACK_RECOMMENDATION
                || actionType == ActionType.PREPARE_LISTING_UPDATE
                || actionType == ActionType.PREPARE_ADS_STRATEGY;
    }

    private Map<String, Object> computeDelta(ActionType actionType,
                                             Map<String, Object> beforeMetrics,
                                             Map<String, Object> afterMetrics) {
        Map<String, Object> delta = new LinkedHashMap<>();
        Map<String, Object> beforeAnalytics = child(beforeMetrics, "analytics");
        Map<String, Object> afterAnalytics = child(afterMetrics, "analytics");
        putNumericDelta(delta, "deltaOpenCount", beforeAnalytics.get("openCount"), afterAnalytics.get("openCount"));
        putNumericDelta(delta, "deltaOrderCount", beforeAnalytics.get("orderCount"), afterAnalytics.get("orderCount"));
        putNumericDelta(delta, "deltaBuyoutCount", beforeAnalytics.get("buyoutCount"), afterAnalytics.get("buyoutCount"));
        putNumericDelta(delta, "deltaAddToCartPercent", beforeAnalytics.get("addToCartPercent"), afterAnalytics.get("addToCartPercent"));
        putNumericDelta(delta, "deltaCartToOrderPercent", beforeAnalytics.get("cartToOrderPercent"), afterAnalytics.get("cartToOrderPercent"));

        Map<String, Object> beforeInventory = child(beforeMetrics, "inventory");
        Map<String, Object> afterInventory = child(afterMetrics, "inventory");
        putNumericDelta(delta, "deltaUnits", beforeInventory.get("totalUnits"), afterInventory.get("totalUnits"));
        delta.put("beforeRiskLevel", beforeInventory.get("inventoryRiskLevel"));
        delta.put("afterRiskLevel", afterInventory.get("inventoryRiskLevel"));
        delta.put("riskImproved", riskScore(afterInventory.get("inventoryRiskLevel")) < riskScore(beforeInventory.get("inventoryRiskLevel")));

        Map<String, Object> beforeRecommendations = child(beforeMetrics, "recommendations");
        Map<String, Object> afterRecommendations = child(afterMetrics, "recommendations");
        delta.put("beforeRecommendationStatus", beforeRecommendations.get("targetStatus"));
        delta.put("afterRecommendationStatus", afterRecommendations.get("targetStatus"));

        Map<String, Object> beforeSync = child(beforeMetrics, "sync");
        Map<String, Object> afterSync = child(afterMetrics, "sync");
        delta.put("beforeStaleDomains", listValue(beforeSync.get("staleDomains")));
        delta.put("afterStaleDomains", listValue(afterSync.get("staleDomains")));

        if (actionType == ActionType.PREPARE_LISTING_UPDATE || actionType == ActionType.PREPARE_ADS_STRATEGY) {
            return Map.of();
        }

        return delta;
    }

    private Evaluation evaluateDelayed(ActionType actionType,
                                       Map<String, Object> baselineMetrics,
                                       Map<String, Object> delayedMetrics,
                                       Map<String, Object> delayedDeltaMetrics) {
        return switch (actionType) {
            case ACK_RECOMMENDATION -> evaluateDelayedAckRecommendation(baselineMetrics, delayedMetrics, delayedDeltaMetrics);
            case RUN_AI_ANALYSIS -> evaluateDelayedRunAiAnalysis(baselineMetrics, delayedMetrics, delayedDeltaMetrics);
            default -> new Evaluation(ActionOutcomeEvaluationResult.INCONCLUSIVE,
                    "This action type does not support delayed reevaluation.");
        };
    }

    private Evaluation evaluateExecutable(WbActionPlanEntity actionPlan,
                                          Map<String, Object> beforeMetrics,
                                          Map<String, Object> afterMetrics,
                                          Map<String, Object> deltaMetrics) {
        if (actionPlan.getStatus() == ActionPlanStatus.FAILED) {
            return new Evaluation(ActionOutcomeEvaluationResult.NEGATIVE,
                    actionPlan.getFailureReason() == null ? "Action execution failed." : actionPlan.getFailureReason());
        }

        return switch (actionPlan.getActionType()) {
            case REFRESH_SYNC -> evaluateRefreshSync(beforeMetrics, afterMetrics);
            case RUN_AI_ANALYSIS -> evaluateRunAiAnalysis(beforeMetrics, afterMetrics);
            case ACK_RECOMMENDATION -> evaluateAckRecommendation(afterMetrics, deltaMetrics);
            case PREPARE_LISTING_UPDATE, PREPARE_ADS_STRATEGY ->
                    new Evaluation(ActionOutcomeEvaluationResult.INCONCLUSIVE,
                            "This action prepared work only and did not execute an external change yet.");
            default -> new Evaluation(ActionOutcomeEvaluationResult.INCONCLUSIVE, "This action type is not outcome-evaluable yet.");
        };
    }

    private Evaluation evaluateRefreshSync(Map<String, Object> beforeMetrics, Map<String, Object> afterMetrics) {
        Map<String, Object> beforeSync = child(beforeMetrics, "sync");
        Map<String, Object> afterSync = child(afterMetrics, "sync");
        List<String> beforeStale = listValue(beforeSync.get("staleDomains"));
        List<String> afterStale = listValue(afterSync.get("staleDomains"));

        if (beforeSync.isEmpty() || afterSync.isEmpty()) {
            return new Evaluation(ActionOutcomeEvaluationResult.INCONCLUSIVE,
                    "Sync state was missing, so refresh outcome could not be evaluated fairly.");
        }
        if (afterStale.size() < beforeStale.size()
                || allCompleted(afterSync)
                || freshnessImproved(beforeSync, afterSync)) {
            return new Evaluation(ActionOutcomeEvaluationResult.SUCCESS,
                    "Sync freshness improved and the targeted stale state was reduced.");
        }
        if (hasFailedStatus(afterSync)) {
            return new Evaluation(ActionOutcomeEvaluationResult.NEGATIVE,
                    "Refresh completed without improving sync freshness and at least one sync domain is failed.");
        }
        return new Evaluation(ActionOutcomeEvaluationResult.NO_EFFECT,
                "Refresh executed, but persisted sync freshness did not materially improve.");
    }

    private Evaluation evaluateRunAiAnalysis(Map<String, Object> beforeMetrics, Map<String, Object> afterMetrics) {
        Map<String, Object> beforeAnalysis = child(beforeMetrics, "analysis");
        Map<String, Object> afterAnalysis = child(afterMetrics, "analysis");
        long beforeCompleted = number(beforeAnalysis.get("completedAnalysisCount"));
        long afterCompleted = number(afterAnalysis.get("completedAnalysisCount"));
        long beforeRecommendations = number(beforeAnalysis.get("generatedRecommendationCount"));
        long afterRecommendations = number(afterAnalysis.get("generatedRecommendationCount"));

        if (afterCompleted > beforeCompleted || afterRecommendations > beforeRecommendations) {
            return new Evaluation(ActionOutcomeEvaluationResult.SUCCESS,
                    "AI analysis completed and persisted downstream analysis artifacts increased.");
        }
        return new Evaluation(ActionOutcomeEvaluationResult.NO_EFFECT,
                "AI analysis executed, but no new persisted analysis or recommendation artifacts were detected.");
    }

    private Evaluation evaluateAckRecommendation(Map<String, Object> afterMetrics, Map<String, Object> deltaMetrics) {
        String beforeStatus = stringValue(deltaMetrics.get("beforeRecommendationStatus"));
        String afterStatus = stringValue(deltaMetrics.get("afterRecommendationStatus"));
        if (RecommendationStatus.OPEN.name().equals(beforeStatus)
                && RecommendationStatus.ACKNOWLEDGED.name().equals(afterStatus)) {
            return new Evaluation(ActionOutcomeEvaluationResult.SUCCESS,
                    "Recommendation status moved from OPEN to ACKNOWLEDGED.");
        }
        if (beforeStatus != null && beforeStatus.equals(afterStatus)) {
            return new Evaluation(ActionOutcomeEvaluationResult.NO_EFFECT,
                    "Recommendation action executed, but the persisted recommendation status did not change.");
        }
        if (child(afterMetrics, "recommendations").isEmpty()) {
            return new Evaluation(ActionOutcomeEvaluationResult.INCONCLUSIVE,
                    "Target recommendation state was unavailable after execution.");
        }
        return new Evaluation(ActionOutcomeEvaluationResult.NO_EFFECT,
                "Recommendation action executed, but no meaningful status transition was detected.");
    }

    private Evaluation evaluateDelayedAckRecommendation(Map<String, Object> baselineMetrics,
                                                        Map<String, Object> delayedMetrics,
                                                        Map<String, Object> delayedDeltaMetrics) {
        Map<String, Object> baselineRecommendations = child(baselineMetrics, "recommendations");
        Map<String, Object> delayedRecommendations = child(delayedMetrics, "recommendations");
        Map<String, Object> baselineInventory = child(baselineMetrics, "inventory");
        Map<String, Object> delayedInventory = child(delayedMetrics, "inventory");

        boolean recommendationSectionMissing = baselineRecommendations.isEmpty() && delayedRecommendations.isEmpty();
        boolean inventorySectionMissing = baselineInventory.isEmpty() && delayedInventory.isEmpty();
        if (recommendationSectionMissing && inventorySectionMissing) {
            return new Evaluation(ActionOutcomeEvaluationResult.INCONCLUSIVE,
                    "Delayed recommendation reevaluation lacked persisted recommendation and inventory metrics.");
        }

        long baselineOpen = number(baselineRecommendations.get("openCount"));
        long delayedOpen = number(delayedRecommendations.get("openCount"));
        long baselineCritical = number(baselineRecommendations.get("criticalOpenCount"));
        long delayedCritical = number(delayedRecommendations.get("criticalOpenCount"));
        boolean riskImproved = Boolean.TRUE.equals(delayedDeltaMetrics.get("riskImproved"));
        int baselineRisk = riskScore(child(baselineMetrics, "inventory").get("inventoryRiskLevel"));
        int delayedRisk = riskScore(child(delayedMetrics, "inventory").get("inventoryRiskLevel"));

        if (delayedOpen < baselineOpen || delayedCritical < baselineCritical || riskImproved) {
            return new Evaluation(ActionOutcomeEvaluationResult.SUCCESS,
                    "Delayed reevaluation detected lower recommendation pressure or improved inventory risk after acknowledgement.");
        }
        if (delayedCritical > baselineCritical || delayedRisk > baselineRisk) {
            return new Evaluation(ActionOutcomeEvaluationResult.NEGATIVE,
                    "Delayed reevaluation detected higher critical recommendation pressure or worse inventory risk after acknowledgement.");
        }
        return new Evaluation(ActionOutcomeEvaluationResult.NO_EFFECT,
                "Delayed reevaluation did not detect a meaningful downstream change after recommendation acknowledgement.");
    }

    private Evaluation evaluateDelayedRunAiAnalysis(Map<String, Object> baselineMetrics,
                                                    Map<String, Object> delayedMetrics,
                                                    Map<String, Object> delayedDeltaMetrics) {
        Map<String, Object> baselineRecommendations = child(baselineMetrics, "recommendations");
        Map<String, Object> delayedRecommendations = child(delayedMetrics, "recommendations");
        Map<String, Object> baselineAnalytics = child(baselineMetrics, "analytics");
        Map<String, Object> delayedAnalytics = child(delayedMetrics, "analytics");
        Map<String, Object> baselineInventory = child(baselineMetrics, "inventory");
        Map<String, Object> delayedInventory = child(delayedMetrics, "inventory");

        boolean recommendationSectionMissing = baselineRecommendations.isEmpty() && delayedRecommendations.isEmpty();
        boolean analyticsSectionMissing = baselineAnalytics.isEmpty() && delayedAnalytics.isEmpty();
        boolean inventorySectionMissing = baselineInventory.isEmpty() && delayedInventory.isEmpty();
        if (recommendationSectionMissing && analyticsSectionMissing && inventorySectionMissing) {
            return new Evaluation(ActionOutcomeEvaluationResult.INCONCLUSIVE,
                    "Delayed AI analysis reevaluation lacked persisted recommendation, analytics, and inventory metrics.");
        }

        long baselineOpen = number(baselineRecommendations.get("openCount"));
        long delayedOpen = number(delayedRecommendations.get("openCount"));
        long baselineCritical = number(baselineRecommendations.get("criticalOpenCount"));
        long delayedCritical = number(delayedRecommendations.get("criticalOpenCount"));
        long baselineOrders = number(baselineAnalytics.get("orderCount"));
        long delayedOrders = number(delayedAnalytics.get("orderCount"));
        boolean riskImproved = Boolean.TRUE.equals(delayedDeltaMetrics.get("riskImproved"));
        int baselineRisk = riskScore(baselineInventory.get("inventoryRiskLevel"));
        int delayedRisk = riskScore(delayedInventory.get("inventoryRiskLevel"));

        if (delayedOpen < baselineOpen || delayedCritical < baselineCritical || delayedOrders > baselineOrders || riskImproved) {
            return new Evaluation(ActionOutcomeEvaluationResult.SUCCESS,
                    "Delayed reevaluation detected reduced recommendation pressure, better orders, or improved inventory risk after AI analysis.");
        }
        if (delayedCritical > baselineCritical || delayedOrders < baselineOrders || delayedRisk > baselineRisk) {
            return new Evaluation(ActionOutcomeEvaluationResult.NEGATIVE,
                    "Delayed reevaluation detected higher critical recommendation pressure, lower orders, or worse inventory risk after AI analysis.");
        }
        return new Evaluation(ActionOutcomeEvaluationResult.NO_EFFECT,
                "Delayed reevaluation did not detect a meaningful downstream change after AI analysis.");
    }

    private boolean freshnessImproved(Map<String, Object> beforeSync, Map<String, Object> afterSync) {
        return booleanValue(afterSync.get("cardsFresh")) && !booleanValue(beforeSync.get("cardsFresh"))
                || booleanValue(afterSync.get("stocksFresh")) && !booleanValue(beforeSync.get("stocksFresh"))
                || booleanValue(afterSync.get("analyticsFresh")) && !booleanValue(beforeSync.get("analyticsFresh"));
    }

    private boolean allCompleted(Map<String, Object> sync) {
        return "COMPLETED".equals(stringValue(sync.get("cardsStatus")))
                && "COMPLETED".equals(stringValue(sync.get("stocksStatus")))
                && "COMPLETED".equals(stringValue(sync.get("analyticsStatus")));
    }

    private boolean hasFailedStatus(Map<String, Object> sync) {
        return "FAILED".equals(stringValue(sync.get("cardsStatus")))
                || "FAILED".equals(stringValue(sync.get("stocksStatus")))
                || "FAILED".equals(stringValue(sync.get("analyticsStatus")));
    }

    private void applyDelayedReevaluationScheduling(WbActionOutcomeEntity outcome,
                                                    WbActionPlanEntity actionPlan,
                                                    OffsetDateTime measuredAt) {
        if (actionPlan.getStatus() != ActionPlanStatus.EXECUTED || !supportsDelayedReevaluation(actionPlan.getActionType())) {
            clearReevaluation(outcome, ActionOutcomeReevaluationStatus.NONE);
            return;
        }

        OffsetDateTime dueAt = measuredAt.plus(delayedWindow(actionPlan.getActionType()));
        outcome.setReevaluationDueAt(dueAt);
        outcome.setReevaluationStatus(ActionOutcomeReevaluationStatus.PENDING);
        outcome.setReevaluationAttemptedAt(null);
        outcome.setReevaluationResult(null);
        outcome.setReevaluationReason(null);
        outcome.setReevaluationMetrics(null);
        outcome.setReevaluationDeltaMetrics(null);
    }

    private void clearReevaluation(WbActionOutcomeEntity outcome, ActionOutcomeReevaluationStatus status) {
        outcome.setReevaluationDueAt(null);
        outcome.setReevaluationStatus(status);
        outcome.setReevaluationAttemptedAt(null);
        outcome.setReevaluationResult(null);
        outcome.setReevaluationReason(null);
        outcome.setReevaluationMetrics(null);
        outcome.setReevaluationDeltaMetrics(null);
    }

    private boolean supportsDelayedReevaluation(ActionType actionType) {
        return actionType == ActionType.RUN_AI_ANALYSIS || actionType == ActionType.ACK_RECOMMENDATION;
    }

    private Duration delayedWindow(ActionType actionType) {
        return controlPlaneService.outcomeReevaluationWindow(actionType, Duration.ofHours(2));
    }

    private void putNumericDelta(Map<String, Object> target, String key, Object before, Object after) {
        if (!(before instanceof Number) || !(after instanceof Number)) {
            return;
        }
        target.put(key, ((Number) after).doubleValue() - ((Number) before).doubleValue());
    }

    private Map<String, Object> child(Map<String, Object> parent, String key) {
        Object value = parent == null ? null : parent.get(key);
        if (value instanceof Map<?, ?> map) {
            Map<String, Object> child = new LinkedHashMap<>();
            map.forEach((k, v) -> child.put(String.valueOf(k), v));
            return child;
        }
        return Map.of();
    }

    private List<String> listValue(Object value) {
        if (value instanceof List<?> list) {
            return list.stream().map(String::valueOf).toList();
        }
        return List.of();
    }

    private String stringValue(Object value) {
        return value == null ? null : String.valueOf(value);
    }

    private boolean booleanValue(Object value) {
        return Boolean.TRUE.equals(value);
    }

    private long number(Object value) {
        return value instanceof Number number ? number.longValue() : 0L;
    }

    private int riskScore(Object riskLevel) {
        if (riskLevel == null) {
            return 0;
        }
        return switch (String.valueOf(riskLevel)) {
            case "CRITICAL" -> 4;
            case "HIGH" -> 3;
            case "MEDIUM" -> 2;
            case "LOW" -> 1;
            default -> 0;
        };
    }

    private Map<String, Object> safeMap(Map<String, Object> value) {
        return value == null ? Map.of() : value;
    }

    private String sanitizeReason(String value, String fallback) {
        if (value == null || value.isBlank()) {
            return fallback;
        }
        return value.length() <= 1000 ? value : value.substring(0, 1000);
    }

    private String format(OffsetDateTime value) {
        return value == null ? null : value.toString();
    }

    private OffsetDateTime toCreatedFrom(LocalDate date) {
        return date == null ? null : date.atStartOfDay().atOffset(ZoneOffset.UTC);
    }

    private OffsetDateTime toCreatedTo(LocalDate date) {
        return date == null ? null : date.atTime(LocalTime.MAX).atOffset(ZoneOffset.UTC);
    }

    private record Evaluation(ActionOutcomeEvaluationResult result, String reason) {
    }
}
