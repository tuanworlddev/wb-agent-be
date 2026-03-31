package com.tuandev.wb_agent_be.service;

import com.tuandev.wb_agent_be.domain.dto.copilot.CopilotAskRequest;
import com.tuandev.wb_agent_be.domain.dto.copilot.CopilotLinkedItemResponse;
import com.tuandev.wb_agent_be.domain.dto.dashboard.DashboardSummaryResponse;
import com.tuandev.wb_agent_be.domain.entity.ActionPlanStatus;
import com.tuandev.wb_agent_be.domain.entity.AiAnalysisIntent;
import com.tuandev.wb_agent_be.domain.entity.RecommendationStatus;
import com.tuandev.wb_agent_be.domain.entity.SkuProblemStatus;
import com.tuandev.wb_agent_be.domain.entity.StrategyStatus;
import com.tuandev.wb_agent_be.domain.entity.WbActionPlanEntity;
import com.tuandev.wb_agent_be.domain.entity.WbRecommendationEntity;
import com.tuandev.wb_agent_be.domain.entity.WbSkuProblemEntity;
import com.tuandev.wb_agent_be.domain.entity.WbStrategyEntity;
import com.tuandev.wb_agent_be.domain.repository.WbActionPlanRepository;
import com.tuandev.wb_agent_be.domain.repository.WbRecommendationRepository;
import com.tuandev.wb_agent_be.domain.repository.WbSkuProblemRepository;
import com.tuandev.wb_agent_be.domain.repository.WbStrategyRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class CopilotContextDataService {

    private final DashboardSummaryService dashboardSummaryService;
    private final WbSkuProblemRepository skuProblemRepository;
    private final WbRecommendationRepository recommendationRepository;
    private final WbActionPlanRepository actionPlanRepository;
    private final WbStrategyRepository strategyRepository;

    @Transactional(readOnly = true)
    public CopilotContextBundle buildContext(Long userId,
                                             Long shopId,
                                             AiAnalysisIntent intent,
                                             CopilotAskRequest request) {
        int limit = request.getLimit() == null ? 5 : Math.max(1, Math.min(request.getLimit(), 10));
        DashboardSummaryResponse dashboardSummary = dashboardSummaryService.getSummary(userId, shopId);

        List<WbSkuProblemEntity> allProblems = skuProblemRepository.findAllByShop_ShopId(shopId).stream()
                .filter(problem -> problem.getStatus() == SkuProblemStatus.OPEN || problem.getStatus() == SkuProblemStatus.ACKNOWLEDGED)
                .sorted(Comparator.comparingInt(WbSkuProblemEntity::getScore).reversed()
                        .thenComparing(WbSkuProblemEntity::getUpdatedAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();
        List<WbRecommendationEntity> allRecommendations = recommendationRepository.findByShop_ShopId(shopId).stream()
                .filter(recommendation -> recommendation.getStatus() == RecommendationStatus.OPEN || recommendation.getStatus() == RecommendationStatus.ACKNOWLEDGED)
                .sorted(Comparator.comparing(WbRecommendationEntity::getPriority).reversed()
                        .thenComparing(WbRecommendationEntity::getUpdatedAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();
        List<WbActionPlanEntity> allActions = actionPlanRepository.findByShop_ShopId(shopId).stream()
                .filter(actionPlan -> actionPlan.getStatus() != ActionPlanStatus.REJECTED)
                .sorted(Comparator.comparing(WbActionPlanEntity::getUpdatedAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();
        List<WbStrategyEntity> allStrategies = strategyRepository.findAllByShop_ShopIdAndStatusOrderByPriorityScoreDescCreatedAtDesc(shopId, StrategyStatus.ACTIVE);

        List<WbSkuProblemEntity> selectedProblems = selectProblems(shopId, intent, request, allProblems, limit);
        List<WbRecommendationEntity> selectedRecommendations = selectRecommendations(shopId, intent, request, allRecommendations, limit);
        List<WbActionPlanEntity> selectedActions = selectActions(shopId, intent, request, allActions, limit);
        List<WbStrategyEntity> selectedStrategies = allStrategies.stream().limit(Math.max(3, limit)).toList();

        Map<String, Object> context = new LinkedHashMap<>();
        context.put("intent", intent.name());
        context.put("seller_question", request.getQuestion());
        context.put("dashboard_health", dashboardDocument(dashboardSummary));
        context.put("sku_problems", selectedProblems.stream().map(this::problemDocument).toList());
        context.put("recommendations", selectedRecommendations.stream().map(this::recommendationDocument).toList());
        context.put("action_plans", selectedActions.stream().map(this::actionDocument).toList());
        context.put("strategy_highlights", selectedStrategies.stream().map(this::strategyDocument).toList());
        context.put("relevant_products", distinctRelevantProducts(selectedProblems, selectedRecommendations, selectedActions));

        return new CopilotContextBundle(
                context,
                selectedProblems.stream().map(this::problemLink).toList(),
                selectedRecommendations.stream().map(this::recommendationLink).toList(),
                selectedActions.stream().map(this::actionLink).toList(),
                selectedStrategies.stream().map(this::strategyLink).toList()
        );
    }

    private List<WbSkuProblemEntity> selectProblems(Long shopId,
                                                    AiAnalysisIntent intent,
                                                    CopilotAskRequest request,
                                                    List<WbSkuProblemEntity> allProblems,
                                                    int limit) {
        if (request.getProblemId() != null) {
            return List.of(skuProblemRepository.findByIdAndShop_ShopId(request.getProblemId(), shopId)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Problem not found")));
        }
        return switch (intent) {
            case EXPLAIN_PROBLEM -> allProblems.stream().limit(1).toList();
            case SHOP_HEALTH_SUMMARY, TOP_PRIORITIES_TODAY, WHAT_SHOULD_I_FIX_FIRST, EXPLAIN_RECOMMENDATION, EXPLAIN_ACTION ->
                    allProblems.stream().limit(limit).toList();
            default -> List.of();
        };
    }

    private List<WbRecommendationEntity> selectRecommendations(Long shopId,
                                                               AiAnalysisIntent intent,
                                                               CopilotAskRequest request,
                                                               List<WbRecommendationEntity> allRecommendations,
                                                               int limit) {
        if (request.getRecommendationId() != null) {
            return List.of(recommendationRepository.findByIdAndShop_ShopId(request.getRecommendationId(), shopId)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Recommendation not found")));
        }
        return switch (intent) {
            case EXPLAIN_RECOMMENDATION -> allRecommendations.stream().limit(1).toList();
            case SHOP_HEALTH_SUMMARY, TOP_PRIORITIES_TODAY, WHAT_SHOULD_I_FIX_FIRST, EXPLAIN_PROBLEM, EXPLAIN_ACTION ->
                    allRecommendations.stream().limit(limit).toList();
            default -> List.of();
        };
    }

    private List<WbActionPlanEntity> selectActions(Long shopId,
                                                   AiAnalysisIntent intent,
                                                   CopilotAskRequest request,
                                                   List<WbActionPlanEntity> allActions,
                                                   int limit) {
        if (request.getActionPlanId() != null) {
            return List.of(actionPlanRepository.findByIdAndShop_ShopId(request.getActionPlanId(), shopId)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Action plan not found")));
        }
        return switch (intent) {
            case EXPLAIN_ACTION -> allActions.stream().limit(1).toList();
            case SHOP_HEALTH_SUMMARY, TOP_PRIORITIES_TODAY, WHAT_SHOULD_I_FIX_FIRST, EXPLAIN_PROBLEM, EXPLAIN_RECOMMENDATION ->
                    allActions.stream().limit(limit).toList();
            default -> List.of();
        };
    }

    private Map<String, Object> dashboardDocument(DashboardSummaryResponse response) {
        Map<String, Object> document = baseDocument();
        document.put("products", response.products());
        document.put("inventory", response.inventory());
        document.put("analytics", response.analytics());
        document.put("recommendations", response.recommendations());
        document.put("problemPressure", response.problemPressure());
        document.put("topCriticalSkuProblems", response.topCriticalSkuProblems());
        document.put("highlights", response.highlights());
        return document;
    }

    private Map<String, Object> problemDocument(WbSkuProblemEntity problem) {
        Map<String, Object> document = baseDocument();
        document.put("id", problem.getId());
        putIfNotNull(document, "nmId", problem.getNmId());
        putIfNotNull(document, "cardId", problem.getCard() == null ? null : problem.getCard().getId());
        document.put("productTitle", problem.getCard() == null ? "Unknown product" : problem.getCard().getTitle());
        document.put("problemType", problem.getProblemType().name());
        document.put("severity", problem.getSeverity().name());
        document.put("score", problem.getScore());
        document.put("reason", problem.getReason());
        document.put("summary", problem.getSummary());
        document.put("suggestedAction", problem.getSuggestedAction());
        document.put("signals", problem.getSignals() == null ? Map.of() : problem.getSignals());
        return document;
    }

    private Map<String, Object> recommendationDocument(WbRecommendationEntity recommendation) {
        Map<String, Object> document = baseDocument();
        document.put("id", recommendation.getId());
        putIfNotNull(document, "nmId", recommendation.getNmId());
        putIfNotNull(document, "cardId", recommendation.getCardId());
        document.put("title", recommendation.getTitle());
        document.put("intent", recommendation.getIntent().name());
        document.put("priority", recommendation.getPriority().name());
        document.put("riskLevel", recommendation.getRiskLevel().name());
        putIfNotNull(document, "problemType", recommendation.getProblemType() == null ? null : recommendation.getProblemType().name());
        document.put("reason", recommendation.getReason());
        document.put("summary", recommendation.getSummary());
        document.put("suggestedAction", recommendation.getSuggestedAction());
        return document;
    }

    private Map<String, Object> actionDocument(WbActionPlanEntity actionPlan) {
        Map<String, Object> document = baseDocument();
        document.put("id", actionPlan.getId());
        document.put("actionType", actionPlan.getActionType().name());
        document.put("status", actionPlan.getStatus().name());
        document.put("executionMode", actionPlan.getExecutionMode().name());
        document.put("title", actionPlan.getTitle());
        document.put("reasonSummary", actionPlan.getReasonSummary());
        document.put("planningDetails", actionPlan.getPlanningDetails() == null ? Map.of() : actionPlan.getPlanningDetails());
        document.put("contextDetails", actionPlan.getContextDetails() == null ? Map.of() : actionPlan.getContextDetails());
        return document;
    }

    private Map<String, Object> strategyDocument(WbStrategyEntity strategy) {
        Map<String, Object> document = baseDocument();
        document.put("id", strategy.getId());
        document.put("strategyType", strategy.getStrategyType().name());
        document.put("priorityScore", strategy.getPriorityScore());
        document.put("riskLevel", strategy.getRiskLevel().name());
        document.put("title", strategy.getTitle());
        document.put("summary", strategy.getSummary());
        document.put("timeHorizon", strategy.getTimeHorizon().name());
        return document;
    }

    private List<Map<String, Object>> distinctRelevantProducts(List<WbSkuProblemEntity> problems,
                                                               List<WbRecommendationEntity> recommendations,
                                                               List<WbActionPlanEntity> actions) {
        Map<Long, Map<String, Object>> products = new LinkedHashMap<>();
        for (WbSkuProblemEntity problem : problems) {
            if (problem.getNmId() != null) {
                Map<String, Object> product = baseDocument();
                product.put("nmId", problem.getNmId());
                product.put("productTitle", problem.getCard() == null ? "Unknown product" : problem.getCard().getTitle());
                putIfNotNull(product, "brand", problem.getCard() == null ? null : problem.getCard().getBrand());
                putIfNotNull(product, "subjectName", problem.getCard() == null ? null : problem.getCard().getSubjectName());
                products.put(problem.getNmId(), product);
            }
        }
        for (WbRecommendationEntity recommendation : recommendations) {
            if (recommendation.getNmId() != null && !products.containsKey(recommendation.getNmId())) {
                Map<String, Object> product = baseDocument();
                product.put("nmId", recommendation.getNmId());
                product.put("productTitle", resolveContextTitle(recommendation.getTitle(), recommendation.getNmId()));
                products.put(recommendation.getNmId(), product);
            }
        }
        for (WbActionPlanEntity action : actions) {
            Long nmId = toLong(action.getContextDetails() == null ? null : action.getContextDetails().get("nmId"));
            if (nmId != null && !products.containsKey(nmId)) {
                Map<String, Object> product = baseDocument();
                product.put("nmId", nmId);
                product.put("productTitle", String.valueOf(action.getContextDetails().getOrDefault("productTitle", action.getTitle())));
                putIfNotNull(product, "brand", action.getContextDetails().get("brand"));
                putIfNotNull(product, "subjectName", action.getContextDetails().get("subjectName"));
                products.put(nmId, product);
            }
        }
        return new ArrayList<>(products.values()).stream().limit(5).toList();
    }

    private Map<String, Object> baseDocument() {
        return new LinkedHashMap<>();
    }

    private void putIfNotNull(Map<String, Object> target, String key, Object value) {
        if (value != null) {
            target.put(key, value);
        }
    }

    private CopilotLinkedItemResponse problemLink(WbSkuProblemEntity problem) {
        return new CopilotLinkedItemResponse(
                problem.getId(),
                "PROBLEM",
                problem.getNmId(),
                problem.getCard() == null ? "Unknown product" : problem.getCard().getTitle(),
                problem.getStatus().name(),
                problem.getReason(),
                problem.getSuggestedAction(),
                "/problem-inbox"
        );
    }

    private CopilotLinkedItemResponse recommendationLink(WbRecommendationEntity recommendation) {
        return new CopilotLinkedItemResponse(
                recommendation.getId(),
                "RECOMMENDATION",
                recommendation.getNmId(),
                recommendation.getTitle(),
                recommendation.getStatus().name(),
                recommendation.getReason(),
                recommendation.getSuggestedAction(),
                "/recommendations"
        );
    }

    private CopilotLinkedItemResponse actionLink(WbActionPlanEntity actionPlan) {
        Long nmId = toLong(actionPlan.getContextDetails() == null ? null : actionPlan.getContextDetails().get("nmId"));
        String title = actionPlan.getContextDetails() == null
                ? actionPlan.getTitle()
                : String.valueOf(actionPlan.getContextDetails().getOrDefault("productTitle", actionPlan.getTitle()));
        return new CopilotLinkedItemResponse(
                actionPlan.getId(),
                "ACTION",
                nmId,
                title,
                actionPlan.getStatus().name(),
                actionPlan.getReasonSummary(),
                actionPlan.getActionType().name(),
                "/action-center"
        );
    }

    private CopilotLinkedItemResponse strategyLink(WbStrategyEntity strategy) {
        return new CopilotLinkedItemResponse(
                strategy.getId(),
                "STRATEGY",
                null,
                strategy.getTitle(),
                strategy.getStatus().name(),
                strategy.getSummary(),
                strategy.getStrategyType().name(),
                "/strategy-center"
        );
    }

    private String resolveContextTitle(String fallback, Long nmId) {
        return fallback == null || fallback.isBlank() ? "NM #" + nmId : fallback;
    }

    private Long toLong(Object value) {
        if (value instanceof Number number) {
            return number.longValue();
        }
        if (value instanceof String stringValue && !stringValue.isBlank()) {
            return Long.parseLong(stringValue);
        }
        return null;
    }

    public record CopilotContextBundle(
            Map<String, Object> contextJson,
            List<CopilotLinkedItemResponse> linkedProblems,
            List<CopilotLinkedItemResponse> linkedRecommendations,
            List<CopilotLinkedItemResponse> linkedActions,
            List<CopilotLinkedItemResponse> linkedStrategies
    ) {
    }
}
