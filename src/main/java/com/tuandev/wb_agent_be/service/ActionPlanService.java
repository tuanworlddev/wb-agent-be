package com.tuandev.wb_agent_be.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tuandev.wb_agent_be.domain.dto.action.ActionPlanCreateRequest;
import com.tuandev.wb_agent_be.domain.dto.action.ActionPlanListResponse;
import com.tuandev.wb_agent_be.domain.dto.action.ActionPlanResponse;
import com.tuandev.wb_agent_be.domain.dto.action.ActionPlanSort;
import com.tuandev.wb_agent_be.domain.dto.ai.AiAnalyzeRequest;
import com.tuandev.wb_agent_be.domain.entity.ActionPlanIntent;
import com.tuandev.wb_agent_be.domain.entity.ActionPlanRiskLevel;
import com.tuandev.wb_agent_be.domain.entity.ActionPlanSourceType;
import com.tuandev.wb_agent_be.domain.entity.ActionPlanStatus;
import com.tuandev.wb_agent_be.domain.entity.ActionTargetType;
import com.tuandev.wb_agent_be.domain.entity.ActionType;
import com.tuandev.wb_agent_be.domain.entity.ActionExecutionMode;
import com.tuandev.wb_agent_be.domain.entity.AiAnalysisIntent;
import com.tuandev.wb_agent_be.domain.entity.RecommendationStatus;
import com.tuandev.wb_agent_be.domain.entity.WbActionPlanEntity;
import com.tuandev.wb_agent_be.domain.entity.WbCardEntity;
import com.tuandev.wb_agent_be.domain.entity.WbRecommendationEntity;
import com.tuandev.wb_agent_be.domain.entity.WbShopEntity;
import com.tuandev.wb_agent_be.domain.entity.WbSkuProblemEntity;
import com.tuandev.wb_agent_be.domain.entity.WbStrategyEntity;
import com.tuandev.wb_agent_be.domain.repository.WbActionPlanRepository;
import com.tuandev.wb_agent_be.domain.repository.WbCardRepository;
import com.tuandev.wb_agent_be.domain.repository.WbRecommendationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class ActionPlanService {

    private static final Set<String> SUPPORTED_REFRESH_SCOPES = Set.of(
            "dashboard",
            "inventory",
            "analytics",
            "ai",
            "recommendations",
            "seo",
            "ads",
            "seasonal"
    );

    private final ShopService shopService;
    private final ShopSyncOrchestratorService shopSyncOrchestratorService;
    private final AiOrchestratorService aiOrchestratorService;
    private final RecommendationService recommendationService;
    private final SafeWriteActionService safeWriteActionService;
    private final ActionOutcomeService actionOutcomeService;
    private final AutopilotPolicyService autopilotPolicyService;
    private final ActionPlanningService actionPlanningService;
    private final WbActionPlanRepository actionPlanRepository;
    private final WbRecommendationRepository recommendationRepository;
    private final WbCardRepository cardRepository;
    private final ObjectMapper objectMapper;

    @Transactional
    public ActionPlanResponse createActionPlan(Long userId, Long shopId, ActionPlanCreateRequest request) {
        WbShopEntity shop = shopService.getOwnedShopOrThrow(userId, shopId);
        if (request == null || request.actionType() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Action type is required");
        }

        ActionDefinition definition = resolveDefinition(shopId, request.actionType(), request.targetId(), safePayload(request.proposedPayload()));
        OffsetDateTime now = OffsetDateTime.now();

        WbActionPlanEntity actionPlan = new WbActionPlanEntity();
        actionPlan.setShop(shop);
        actionPlan.setSourceType(ActionPlanSourceType.OPERATOR);
        actionPlan.setIntent(definition.intent());
        actionPlan.setActionType(request.actionType());
        actionPlan.setTargetType(definition.targetType());
        actionPlan.setTargetId(definition.targetId());
        actionPlan.setTitle(definition.title());
        actionPlan.setReasonSummary(definition.reasonSummary());
        actionPlan.setProposedPayload(definition.payload());
        actionPlan.setRiskLevel(definition.riskLevel());
        AutopilotPolicyDecision policyDecision = autopilotPolicyService.resolve(request.actionType(), definition.riskLevel());
        actionPlan.setExecutionMode(policyDecision.executionMode());
        actionPlan.setPolicyDetails(policyDecision.toPolicyDetails());
        actionPlan.setPlanningDetails(actionPlanningService.planStandaloneAction(
                request.actionType(),
                definition.riskLevel(),
                policyDecision.toPolicyDetails()
        ));
        actionPlan.setContextDetails(buildContextDetails(
                shop.getShopId(),
                definition.targetType(),
                definition.targetId(),
                request.actionType(),
                definition.payload(),
                null,
                null
        ));
        actionPlan.setStatus(ActionPlanStatus.PENDING_APPROVAL);
        actionPlan.setFailureReason(null);
        actionPlan.setCreatedAt(now);
        actionPlan.setUpdatedAt(now);
        actionPlan.setApprovedAt(null);
        actionPlan.setApprovedByUserId(null);
        actionPlan.setExecutedAt(null);
        actionPlan.setExecutionDetails(Map.of());
        return toResponse(actionPlanRepository.save(actionPlan));
    }

    @Transactional
    WbActionPlanEntity createGeneratedActionPlan(WbShopEntity shop,
                                                 ActionPlanSourceType sourceType,
                                                 ActionPlanIntent intent,
                                                 ActionType actionType,
                                                 ActionTargetType targetType,
                                                 Long targetId,
                                                 String title,
                                                 String reasonSummary,
                                                 Map<String, Object> proposedPayload,
                                                 ActionPlanRiskLevel riskLevel,
                                                 Map<String, Object> planningDetails) {
        return createGeneratedActionPlan(
                shop,
                sourceType,
                intent,
                actionType,
                targetType,
                targetId,
                title,
                reasonSummary,
                proposedPayload,
                riskLevel,
                planningDetails,
                null,
                null
        );
    }

    @Transactional
    WbActionPlanEntity createGeneratedActionPlan(WbShopEntity shop,
                                                 ActionPlanSourceType sourceType,
                                                 ActionPlanIntent intent,
                                                 ActionType actionType,
                                                 ActionTargetType targetType,
                                                 Long targetId,
                                                 String title,
                                                 String reasonSummary,
                                                 Map<String, Object> proposedPayload,
                                                 ActionPlanRiskLevel riskLevel,
                                                 Map<String, Object> planningDetails,
                                                 WbStrategyEntity linkedStrategy,
                                                 Integer strategyPosition) {
        OffsetDateTime now = OffsetDateTime.now();
        WbActionPlanEntity actionPlan = new WbActionPlanEntity();
        actionPlan.setShop(shop);
        actionPlan.setSourceType(sourceType);
        actionPlan.setIntent(intent);
        actionPlan.setActionType(actionType);
        actionPlan.setTargetType(targetType);
        actionPlan.setTargetId(targetId);
        actionPlan.setTitle(title);
        actionPlan.setReasonSummary(reasonSummary);
        actionPlan.setProposedPayload(safePayload(proposedPayload));
        actionPlan.setRiskLevel(riskLevel);
        AutopilotPolicyDecision policyDecision = autopilotPolicyService.resolve(actionType, riskLevel);
        actionPlan.setExecutionMode(policyDecision.executionMode());
        actionPlan.setPolicyDetails(policyDecision.toPolicyDetails());
        actionPlan.setPlanningDetails(safePayload(planningDetails));
        actionPlan.setContextDetails(buildContextDetails(
                shop.getShopId(),
                targetType,
                targetId,
                actionType,
                proposedPayload,
                linkedStrategy,
                strategyPosition
        ));
        actionPlan.setStatus(ActionPlanStatus.PENDING_APPROVAL);
        actionPlan.setFailureReason(null);
        actionPlan.setCreatedAt(now);
        actionPlan.setUpdatedAt(now);
        actionPlan.setApprovedAt(null);
        actionPlan.setApprovedByUserId(null);
        actionPlan.setExecutedAt(null);
        actionPlan.setExecutionDetails(Map.of());
        return actionPlanRepository.save(actionPlan);
    }

    public ActionPlanListResponse listActionPlans(Long userId,
                                                  Long shopId,
                                                  ActionPlanStatus status,
                                                  ActionType actionType,
                                                  ActionPlanIntent intent,
                                                  ActionPlanRiskLevel riskLevel,
                                                  ActionExecutionMode executionMode,
                                                  ActionPlanSourceType sourceType,
                                                  String linkedProblemType,
                                                  String linkedRecommendationIntent,
                                                  Long nmId,
                                                  LocalDate createdFrom,
                                                  LocalDate createdTo,
                                                  ActionPlanSort sort,
                                                  int page,
                                                  int size) {
        shopService.getOwnedShopOrThrow(userId, shopId);

        int normalizedPage = Math.max(page, 0);
        int normalizedSize = Math.min(Math.max(size, 1), 100);
        ActionPlanSort normalizedSort = sort == null ? ActionPlanSort.CREATED_AT_DESC : sort;
        OffsetDateTime createdFromTs = toCreatedFrom(createdFrom);
        OffsetDateTime createdToTs = toCreatedTo(createdTo);

        List<ActionPlanResponse> filtered = actionPlanRepository.findByShop_ShopId(shopId).stream()
                .filter(actionPlan -> status == null || actionPlan.getStatus() == status)
                .filter(actionPlan -> actionType == null || actionPlan.getActionType() == actionType)
                .filter(actionPlan -> intent == null || actionPlan.getIntent() == intent)
                .filter(actionPlan -> riskLevel == null || actionPlan.getRiskLevel() == riskLevel)
                .filter(actionPlan -> executionMode == null || actionPlan.getExecutionMode() == executionMode)
                .filter(actionPlan -> sourceType == null || actionPlan.getSourceType() == sourceType)
                .filter(actionPlan -> linkedProblemType == null || linkedProblemType.equals(String.valueOf(actionPlan.getContextDetails().getOrDefault("linkedProblemType", ""))))
                .filter(actionPlan -> linkedRecommendationIntent == null || linkedRecommendationIntent.equals(String.valueOf(actionPlan.getContextDetails().getOrDefault("linkedRecommendationIntent", ""))))
                .filter(actionPlan -> nmId == null || nmId.equals(toLong(actionPlan.getContextDetails().get("nmId"))))
                .filter(actionPlan -> createdFromTs == null || !actionPlan.getCreatedAt().isBefore(createdFromTs))
                .filter(actionPlan -> createdToTs == null || !actionPlan.getCreatedAt().isAfter(createdToTs))
                .sorted(comparatorFor(normalizedSort))
                .map(this::toResponse)
                .toList();

        int fromIndex = Math.min(normalizedPage * normalizedSize, filtered.size());
        int toIndex = Math.min(fromIndex + normalizedSize, filtered.size());
        int totalPages = filtered.isEmpty() ? 0 : (int) Math.ceil((double) filtered.size() / normalizedSize);

        return new ActionPlanListResponse(
                filtered.subList(fromIndex, toIndex),
                normalizedPage,
                normalizedSize,
                filtered.size(),
                totalPages,
                normalizedSort
        );
    }

    public ActionPlanResponse getActionPlan(Long userId, Long shopId, Long actionPlanId) {
        shopService.getOwnedShopOrThrow(userId, shopId);
        return toResponse(findOwnedActionPlan(shopId, actionPlanId));
    }

    @Transactional
    public ActionPlanResponse approveActionPlan(Long userId, Long shopId, Long actionPlanId) {
        shopService.getOwnedShopOrThrow(userId, shopId);
        WbActionPlanEntity actionPlan = findOwnedActionPlan(shopId, actionPlanId);
        if (actionPlan.getStatus() != ActionPlanStatus.PENDING_APPROVAL) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Only pending action plans can be approved");
        }

        OffsetDateTime now = OffsetDateTime.now();
        actionPlan.setStatus(ActionPlanStatus.APPROVED);
        actionPlan.setApprovedAt(now);
        actionPlan.setApprovedByUserId(userId);
        actionPlan.setUpdatedAt(now);
        actionPlan.setFailureReason(null);
        actionPlanRepository.save(actionPlan);

        if (!isExecutable(actionPlan.getActionType())) {
            actionOutcomeService.recordPrepareOnlyOutcome(actionPlan);
            return toResponse(actionPlan);
        }

        ActionOutcomeMetricsService.MeasurementSnapshot beforeSnapshot = actionOutcomeService.captureBefore(actionPlan);
        actionPlan.setStatus(ActionPlanStatus.EXECUTING);
        actionPlan.setUpdatedAt(OffsetDateTime.now());
        actionPlanRepository.save(actionPlan);

        try {
            executeApprovedAction(userId, shopId, actionPlan);
            actionPlan.setStatus(ActionPlanStatus.EXECUTED);
            actionPlan.setExecutedAt(OffsetDateTime.now());
            actionPlan.setUpdatedAt(actionPlan.getExecutedAt());
            actionPlan.setFailureReason(null);
        } catch (ResponseStatusException ex) {
            actionPlan.setStatus(ActionPlanStatus.FAILED);
            actionPlan.setUpdatedAt(OffsetDateTime.now());
            actionPlan.setFailureReason(sanitizeFailureReason(ex.getReason()));
        } catch (Exception ex) {
            actionPlan.setStatus(ActionPlanStatus.FAILED);
            actionPlan.setUpdatedAt(OffsetDateTime.now());
            actionPlan.setFailureReason(sanitizeFailureReason(ex.getMessage()));
        }

        WbActionPlanEntity saved = actionPlanRepository.save(actionPlan);
        actionOutcomeService.recordExecutableOutcome(saved, beforeSnapshot);
        return toResponse(saved);
    }

    @Transactional
    public ActionPlanResponse completeActionPlan(Long userId, Long shopId, Long actionPlanId) {
        shopService.getOwnedShopOrThrow(userId, shopId);
        WbActionPlanEntity actionPlan = findOwnedActionPlan(shopId, actionPlanId);
        if (actionPlan.getStatus() != ActionPlanStatus.APPROVED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Only approved prepare-only action plans can be completed");
        }
        if (isExecutable(actionPlan.getActionType())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Executable action plans cannot be manually completed");
        }

        OffsetDateTime now = OffsetDateTime.now();
        actionPlan.setStatus(ActionPlanStatus.COMPLETED);
        actionPlan.setUpdatedAt(now);
        actionPlan.setFailureReason(null);

        Map<String, Object> details = new java.util.LinkedHashMap<>(safePayload(actionPlan.getExecutionDetails()));
        details.putIfAbsent("completionMode", "SELLER_CONFIRMED");
        details.put("completedAt", now.toString());
        actionPlan.setExecutionDetails(details);
        return toResponse(actionPlanRepository.save(actionPlan));
    }

    @Transactional
    public WbActionPlanEntity createAndAutoExecuteSystemActionPlan(WbShopEntity shop,
                                                                   ActionPlanIntent intent,
                                                                   ActionType actionType,
                                                                   ActionTargetType targetType,
                                                                   Long targetId,
                                                                   String title,
                                                                   String reasonSummary,
                                                                   Map<String, Object> proposedPayload,
                                                                   ActionPlanRiskLevel riskLevel) {
        WbActionPlanEntity actionPlan = createGeneratedActionPlan(
                shop,
                ActionPlanSourceType.SYSTEM,
                intent,
                actionType,
                targetType,
                targetId,
                title,
                reasonSummary,
                proposedPayload,
                riskLevel,
                actionPlanningService.planStandaloneAction(
                        actionType,
                        riskLevel,
                        autopilotPolicyService.resolve(actionType, riskLevel).toPolicyDetails()
                )
        );

        if (actionPlan.getExecutionMode() != ActionExecutionMode.AUTO_EXECUTABLE) {
            return actionPlan;
        }

        OffsetDateTime now = OffsetDateTime.now();
        actionPlan.setStatus(ActionPlanStatus.APPROVED);
        actionPlan.setApprovedAt(now);
        actionPlan.setApprovedByUserId(null);
        actionPlan.setUpdatedAt(now);
        actionPlan.setFailureReason(null);
        actionPlanRepository.save(actionPlan);

        actionPlan.setStatus(ActionPlanStatus.EXECUTING);
        actionPlan.setUpdatedAt(OffsetDateTime.now());
        actionPlanRepository.save(actionPlan);

        ActionOutcomeMetricsService.MeasurementSnapshot beforeSnapshot = actionOutcomeService.captureBefore(actionPlan);
        try {
            executeSystemApprovedAction(actionPlan);
            actionPlan.setStatus(ActionPlanStatus.EXECUTED);
            actionPlan.setExecutedAt(OffsetDateTime.now());
            actionPlan.setUpdatedAt(actionPlan.getExecutedAt());
            actionPlan.setFailureReason(null);
            
            Map<String, Object> details = new java.util.LinkedHashMap<>(actionPlan.getExecutionDetails());
            details.put("automationReason", actionPlan.getPolicyDetails().getOrDefault("policyReason", "Allowed by autopilot policy"));
            details.put("policySource", actionPlan.getPolicyDetails().getOrDefault("policySource", "UNKNOWN"));
            actionPlan.setExecutionDetails(details);
        } catch (ResponseStatusException ex) {
            actionPlan.setStatus(ActionPlanStatus.FAILED);
            actionPlan.setUpdatedAt(OffsetDateTime.now());
            actionPlan.setFailureReason(sanitizeFailureReason(ex.getReason()));
        } catch (Exception ex) {
            actionPlan.setStatus(ActionPlanStatus.FAILED);
            actionPlan.setUpdatedAt(OffsetDateTime.now());
            actionPlan.setFailureReason(sanitizeFailureReason(ex.getMessage()));
        }
        WbActionPlanEntity saved = actionPlanRepository.save(actionPlan);
        actionOutcomeService.recordExecutableOutcome(saved, beforeSnapshot);
        return saved;
    }

    @Transactional
    public ActionPlanResponse rejectActionPlan(Long userId, Long shopId, Long actionPlanId) {
        shopService.getOwnedShopOrThrow(userId, shopId);
        WbActionPlanEntity actionPlan = findOwnedActionPlan(shopId, actionPlanId);
        if (actionPlan.getStatus() != ActionPlanStatus.PENDING_APPROVAL) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Only pending action plans can be rejected");
        }

        OffsetDateTime now = OffsetDateTime.now();
        actionPlan.setStatus(ActionPlanStatus.REJECTED);
        actionPlan.setUpdatedAt(now);
        actionPlan.setFailureReason(null);
        return toResponse(actionPlanRepository.save(actionPlan));
    }

    @Transactional
    public ActionPlanResponse dismissActionPlan(Long userId, Long shopId, Long actionPlanId) {
        return rejectActionPlan(userId, shopId, actionPlanId);
    }

    private void executeApprovedAction(Long userId, Long shopId, WbActionPlanEntity actionPlan) {
        switch (actionPlan.getActionType()) {
            case REFRESH_SYNC -> {
                String scope = String.valueOf(actionPlan.getProposedPayload().getOrDefault("scope", "dashboard"));
                shopSyncOrchestratorService.refreshForPage(userId, shopId, scope);
            }
            case RUN_AI_ANALYSIS -> {
                AiAnalyzeRequest request = objectMapper.convertValue(actionPlan.getProposedPayload(), AiAnalyzeRequest.class);
                if (request.getFilters() == null) {
                    request.setFilters(Map.of());
                }
                aiOrchestratorService.analyzeShop(userId, shopId, request);
            }
            case ACK_RECOMMENDATION -> recommendationService.acknowledgeRecommendation(userId, shopId, actionPlan.getTargetId());
            case CREATE_SELLER_TAG, ASSIGN_SELLER_TAG_TO_CARD, UPDATE_CARD_DESCRIPTION, UPDATE_SELLER_TAG, DELETE_SELLER_TAG -> {
                Map<String, Object> executionDetails = safeWriteActionService.executeApprovedWriteAction(actionPlan);
                actionPlan.setExecutionDetails(executionDetails);
            }
            default -> throw new ResponseStatusException(HttpStatus.CONFLICT, "Action type is not executable");
        }
    }

    private ActionDefinition resolveDefinition(Long shopId,
                                               ActionType actionType,
                                               Long targetId,
                                               Map<String, Object> proposedPayload) {
        return switch (actionType) {
            case REFRESH_SYNC -> resolveRefreshSync(targetId, proposedPayload);
            case RUN_AI_ANALYSIS -> resolveRunAiAnalysis(targetId, proposedPayload);
            case ACK_RECOMMENDATION -> resolveAcknowledgeRecommendation(shopId, targetId, proposedPayload);
            case CREATE_SELLER_TAG -> resolveCreateSellerTag(shopId, proposedPayload);
            case ASSIGN_SELLER_TAG_TO_CARD -> resolveAssignSellerTagToCard(shopId, targetId, proposedPayload);
            case UPDATE_CARD_DESCRIPTION -> resolveUpdateCardDescription(shopId, targetId, proposedPayload);
            case UPDATE_SELLER_TAG -> resolveUpdateSellerTag(shopId, proposedPayload);
            case DELETE_SELLER_TAG -> resolveDeleteSellerTag(shopId, proposedPayload);
            case PREPARE_LISTING_UPDATE -> resolvePrepareListingUpdate(shopId, targetId, proposedPayload);
            case PREPARE_ADS_STRATEGY -> resolvePrepareAdsStrategy(shopId, targetId, proposedPayload);
            case PREPARE_REPLY_DRAFT -> resolvePrepareReplyDraft(targetId, proposedPayload);
        };
    }

    private ActionDefinition resolveRefreshSync(Long targetId, Map<String, Object> payload) {
        String scope = String.valueOf(payload.getOrDefault("scope", "dashboard")).toLowerCase(Locale.ROOT);
        if (!SUPPORTED_REFRESH_SCOPES.contains(scope)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unsupported refresh scope");
        }

        return new ActionDefinition(
                ActionPlanIntent.SYNC_OPERATIONS,
                ActionTargetType.SHOP,
                targetId,
                "Refresh " + scope + " data",
                "Queue a safe background refresh for the shop data needed by the " + scope + " view.",
                Map.of("scope", scope),
                ActionPlanRiskLevel.LOW
        );
    }

    private ActionDefinition resolveRunAiAnalysis(Long targetId, Map<String, Object> payload) {
        AiAnalyzeRequest request = objectMapper.convertValue(payload, AiAnalyzeRequest.class);
        if (request.getIntent() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "AI analysis intent is required");
        }
        if (request.getWindowDays() == null) {
            request.setWindowDays(30);
        }
        if (request.getLimit() == null) {
            request.setLimit(10);
        }
        if (request.getFilters() == null) {
            request.setFilters(Map.of());
        }

        return new ActionDefinition(
                ActionPlanIntent.AI_ANALYSIS,
                ActionTargetType.SHOP,
                targetId,
                "Run AI analysis: " + humanizeEnum(request.getIntent().name()),
                "Generate a fresh AI analysis from persisted shop-scoped data using the selected intent.",
                objectMapper.convertValue(request, Map.class),
                ActionPlanRiskLevel.MEDIUM
        );
    }

    private ActionDefinition resolveAcknowledgeRecommendation(Long shopId, Long targetId, Map<String, Object> payload) {
        if (targetId == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Recommendation target is required");
        }
        WbRecommendationEntity recommendation = recommendationRepository.findByIdAndShop_ShopId(targetId, shopId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Recommendation not found"));
        if (recommendation.getStatus() != RecommendationStatus.OPEN) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Only OPEN recommendations can be acknowledged");
        }

        return new ActionDefinition(
                ActionPlanIntent.RECOMMENDATION_MANAGEMENT,
                ActionTargetType.RECOMMENDATION,
                targetId,
                "Acknowledge recommendation",
                "Mark this recommendation as acknowledged so it moves into active seller review.",
                payload.isEmpty() ? Map.of("recommendationId", targetId) : payload,
                ActionPlanRiskLevel.LOW
        );
    }

    private ActionDefinition resolveCreateSellerTag(Long shopId, Map<String, Object> payload) {
        Map<String, Object> normalizedPayload = safeWriteActionService.validateAndNormalize(ActionType.CREATE_SELLER_TAG, payload);
        return new ActionDefinition(
                ActionPlanIntent.LISTING_OPTIMIZATION,
                ActionTargetType.SHOP,
                shopId,
                "Create seller tag",
                "Create a narrowly scoped internal WB seller tag for low-risk product organization and operational workflows.",
                normalizedPayload,
                ActionPlanRiskLevel.LOW
        );
    }

    private ActionDefinition resolveAssignSellerTagToCard(Long shopId, Long targetId, Map<String, Object> payload) {
        WbCardEntity card = requireCard(shopId, targetId);
        Map<String, Object> payloadWithNmId = new java.util.LinkedHashMap<>(payload == null ? Map.of() : payload);
        payloadWithNmId.put("nmId", card.getNmId());
        payloadWithNmId.put("cardId", card.getId());
        Map<String, Object> normalizedPayload = safeWriteActionService.validateAndNormalize(ActionType.ASSIGN_SELLER_TAG_TO_CARD, payloadWithNmId);
        return new ActionDefinition(
                ActionPlanIntent.LISTING_OPTIMIZATION,
                ActionTargetType.CARD,
                card.getId(),
                "Assign seller tag to card",
                "Attach one approved internal WB seller tag to " + safeTitle(card.getTitle()) + " without changing buyer-visible listing content.",
                normalizedPayload,
                ActionPlanRiskLevel.LOW
        );
    }

    private ActionDefinition resolveUpdateCardDescription(Long shopId, Long targetId, Map<String, Object> payload) {
        WbCardEntity card = requireCard(shopId, targetId);
        Map<String, Object> payloadWithCardContext = new java.util.LinkedHashMap<>(payload == null ? Map.of() : payload);
        payloadWithCardContext.put("nmId", card.getNmId());
        payloadWithCardContext.put("cardId", card.getId());
        payloadWithCardContext.putIfAbsent("expectedCurrentDescriptionHash", sha256Hex(card.getDescription()));
        Map<String, Object> normalizedPayload = safeWriteActionService.validateAndNormalize(ActionType.UPDATE_CARD_DESCRIPTION, payloadWithCardContext);
        return new ActionDefinition(
                ActionPlanIntent.LISTING_OPTIMIZATION,
                ActionTargetType.CARD,
                card.getId(),
                "Update card description",
                "Apply one approved micro-update to the buyer-visible description for " + safeTitle(card.getTitle()) + " while preserving the rest of the live WB card state.",
                normalizedPayload,
                ActionPlanRiskLevel.MEDIUM
        );
    }

    private ActionDefinition resolveDeleteSellerTag(Long shopId, Map<String, Object> payload) {
        Map<String, Object> normalizedPayload = safeWriteActionService.validateAndNormalize(ActionType.DELETE_SELLER_TAG, payload);
        String label = normalizedPayload.containsKey("tagName")
                ? String.valueOf(normalizedPayload.get("tagName"))
                : "tag " + normalizedPayload.get("tagId");
        return new ActionDefinition(
                ActionPlanIntent.LISTING_OPTIMIZATION,
                ActionTargetType.SHOP,
                shopId,
                "Delete seller tag",
                "Delete the approved internal WB seller tag " + label + " through the content tags API.",
                normalizedPayload,
                ActionPlanRiskLevel.LOW
        );
    }

    private ActionDefinition resolveUpdateSellerTag(Long shopId, Map<String, Object> payload) {
        Map<String, Object> normalizedPayload = safeWriteActionService.validateAndNormalize(ActionType.UPDATE_SELLER_TAG, payload);
        return new ActionDefinition(
                ActionPlanIntent.LISTING_OPTIMIZATION,
                ActionTargetType.SHOP,
                shopId,
                "Update seller tag",
                "Update one approved internal WB seller tag name and color through the content tags API.",
                normalizedPayload,
                ActionPlanRiskLevel.LOW
        );
    }

    private ActionDefinition resolvePrepareListingUpdate(Long shopId, Long targetId, Map<String, Object> payload) {
        WbCardEntity card = requireCard(shopId, targetId);
        return new ActionDefinition(
                ActionPlanIntent.LISTING_OPTIMIZATION,
                ActionTargetType.CARD,
                card.getId(),
                "Prepare listing update draft",
                "Prepare a seller-reviewed listing optimization draft for " + safeTitle(card.getTitle()) + ".",
                payload.isEmpty() ? Map.of("cardId", card.getId(), "nmId", card.getNmId()) : payload,
                ActionPlanRiskLevel.MEDIUM
        );
    }

    private ActionDefinition resolvePrepareAdsStrategy(Long shopId, Long targetId, Map<String, Object> payload) {
        WbCardEntity card = requireCard(shopId, targetId);
        return new ActionDefinition(
                ActionPlanIntent.ADS_STRATEGY,
                ActionTargetType.CARD,
                card.getId(),
                "Prepare ads strategy draft",
                "Prepare a seller-reviewed ads strategy draft for " + safeTitle(card.getTitle()) + ".",
                payload.isEmpty() ? Map.of("cardId", card.getId(), "nmId", card.getNmId()) : payload,
                ActionPlanRiskLevel.MEDIUM
        );
    }

    private ActionDefinition resolvePrepareReplyDraft(Long targetId, Map<String, Object> payload) {
        if (!payload.containsKey("threadId")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Reply draft actions require threadId in payload");
        }

        return new ActionDefinition(
                ActionPlanIntent.COMMUNICATION_DRAFTING,
                ActionTargetType.REVIEW_THREAD,
                targetId,
                "Prepare reply draft",
                "Prepare a seller-reviewed reply draft for a Wildberries customer communication thread.",
                payload,
                ActionPlanRiskLevel.LOW
        );
    }

    private WbCardEntity requireCard(Long shopId, Long cardId) {
        if (cardId == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Card target is required");
        }
        return cardRepository.findByIdAndShop_ShopId(cardId, shopId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Card not found"));
    }

    private boolean isExecutable(ActionType actionType) {
        return actionType == ActionType.REFRESH_SYNC
                || actionType == ActionType.RUN_AI_ANALYSIS
                || actionType == ActionType.ACK_RECOMMENDATION
                || actionType == ActionType.CREATE_SELLER_TAG
                || actionType == ActionType.ASSIGN_SELLER_TAG_TO_CARD
                || actionType == ActionType.UPDATE_CARD_DESCRIPTION
                || actionType == ActionType.UPDATE_SELLER_TAG
                || actionType == ActionType.DELETE_SELLER_TAG;
    }

    ActionExecutionMode determineExecutionMode(ActionType actionType, ActionPlanRiskLevel riskLevel) {
        return autopilotPolicyService.resolve(actionType, riskLevel).executionMode();
    }

    private void executeSystemApprovedAction(WbActionPlanEntity actionPlan) {
        switch (actionPlan.getActionType()) {
            case REFRESH_SYNC -> {
                String scope = String.valueOf(actionPlan.getProposedPayload().getOrDefault("scope", "dashboard"));
                shopSyncOrchestratorService.refreshForShop(actionPlan.getShop().getShopId(), scope);
            }
            case RUN_AI_ANALYSIS -> {
                AiAnalyzeRequest request = objectMapper.convertValue(actionPlan.getProposedPayload(), AiAnalyzeRequest.class);
                if (request.getFilters() == null) {
                    request.setFilters(Map.of());
                }
                aiOrchestratorService.analyzeShopInternal(actionPlan.getShop().getShopId(), request);
            }
            case ACK_RECOMMENDATION -> {
                recommendationService.systemAcknowledgeRecommendation(actionPlan.getShop().getShopId(), actionPlan.getTargetId());
            }
            case CREATE_SELLER_TAG, ASSIGN_SELLER_TAG_TO_CARD, UPDATE_CARD_DESCRIPTION, UPDATE_SELLER_TAG, DELETE_SELLER_TAG -> {
                Map<String, Object> executionDetails = safeWriteActionService.executeApprovedWriteAction(actionPlan);
                actionPlan.setExecutionDetails(executionDetails);
            }
            default -> throw new ResponseStatusException(HttpStatus.CONFLICT, "Action type is not system executable");
        }
    }

    private WbActionPlanEntity findOwnedActionPlan(Long shopId, Long actionPlanId) {
        return actionPlanRepository.findByIdAndShop_ShopId(actionPlanId, shopId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Action plan not found"));
    }

    ActionPlanResponse toResponse(WbActionPlanEntity actionPlan) {
        Map<String, Object> contextDetails = safePayload(actionPlan.getContextDetails());
        return new ActionPlanResponse(
                actionPlan.getId(),
                actionPlan.getShop().getShopId(),
                actionPlan.getSourceType(),
                actionPlan.getIntent(),
                actionPlan.getActionType(),
                actionPlan.getTargetType(),
                actionPlan.getTargetId(),
                actionPlan.getTitle(),
                actionPlan.getReasonSummary(),
                safePayload(actionPlan.getProposedPayload()),
                actionPlan.getRiskLevel(),
                actionPlan.getStatus(),
                actionPlan.getExecutionMode(),
                actionPlan.getFailureReason(),
                actionPlan.getCreatedAt().toString(),
                actionPlan.getUpdatedAt().toString(),
                actionPlan.getApprovedAt() == null ? null : actionPlan.getApprovedAt().toString(),
                actionPlan.getApprovedByUserId(),
                actionPlan.getExecutedAt() == null ? null : actionPlan.getExecutedAt().toString(),
                toLong(contextDetails.get("linkedRecommendationId")),
                toStringValue(contextDetails.get("linkedRecommendationIntent")),
                toLong(contextDetails.get("linkedProblemId")),
                toStringValue(contextDetails.get("linkedProblemType")),
                toStringValue(contextDetails.get("linkedProblemStatus")),
                toLong(contextDetails.get("linkedStrategyId")),
                toStringValue(contextDetails.get("linkedStrategyType")),
                toInteger(contextDetails.get("strategyPosition")),
                toLong(contextDetails.get("nmId")),
                toLong(contextDetails.get("cardId")),
                toStringValue(contextDetails.get("productTitle")),
                toStringValue(contextDetails.get("brand")),
                toStringValue(contextDetails.get("subjectName")),
                safePayload(actionPlan.getExecutionDetails()),
                safePayload(actionPlan.getPolicyDetails()),
                safePayload(actionPlan.getPlanningDetails()),
                contextDetails
        );
    }

    private Comparator<WbActionPlanEntity> comparatorFor(ActionPlanSort sort) {
        return switch (sort) {
            case CREATED_AT_ASC -> Comparator.comparing(WbActionPlanEntity::getCreatedAt)
                    .thenComparing(WbActionPlanEntity::getId);
            case UPDATED_AT_DESC -> Comparator.comparing(WbActionPlanEntity::getUpdatedAt, Comparator.nullsLast(Comparator.reverseOrder()))
                    .thenComparing(WbActionPlanEntity::getCreatedAt, Comparator.reverseOrder());
            case STATUS_ASC -> Comparator.comparing((WbActionPlanEntity entity) -> entity.getStatus().name())
                    .thenComparing(WbActionPlanEntity::getCreatedAt, Comparator.reverseOrder());
            case CREATED_AT_DESC -> Comparator.comparing(WbActionPlanEntity::getCreatedAt, Comparator.reverseOrder())
                    .thenComparing(WbActionPlanEntity::getId, Comparator.reverseOrder());
        };
    }

    private OffsetDateTime toCreatedFrom(LocalDate date) {
        return date == null ? null : date.atStartOfDay().atOffset(ZoneOffset.UTC);
    }

    private OffsetDateTime toCreatedTo(LocalDate date) {
        return date == null ? null : date.atTime(LocalTime.MAX).atOffset(ZoneOffset.UTC);
    }

    private Map<String, Object> safePayload(Map<String, Object> payload) {
        return payload == null ? Map.of() : payload;
    }

    private String sha256Hex(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest((value == null ? "" : value.trim()).getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is not available", ex);
        }
    }

    private String sanitizeFailureReason(String message) {
        if (message == null || message.isBlank()) {
            return "Action execution failed";
        }
        String normalized = message.replaceAll("[\\r\\n\\t]+", " ").trim();
        return normalized.length() > 1000 ? normalized.substring(0, 1000) : normalized;
    }

    private String humanizeEnum(String value) {
        return value.toLowerCase(Locale.ROOT).replace('_', ' ');
    }

    private String safeTitle(String title) {
        return title == null || title.isBlank() ? "selected product" : title;
    }

    private Map<String, Object> buildContextDetails(Long shopId,
                                                    ActionTargetType targetType,
                                                    Long targetId,
                                                    ActionType actionType,
                                                    Map<String, Object> proposedPayload,
                                                    WbStrategyEntity linkedStrategy,
                                                    Integer strategyPosition) {
        Map<String, Object> context = new java.util.LinkedHashMap<>();
        if (linkedStrategy != null) {
            context.put("linkedStrategyId", linkedStrategy.getId());
            context.put("linkedStrategyType", linkedStrategy.getStrategyType().name());
            context.put("strategyPosition", strategyPosition);
        }

        Map<String, Object> payload = safePayload(proposedPayload);
        if (payload.containsKey("nmId")) {
            context.put("nmId", toLong(payload.get("nmId")));
        }
        if (payload.containsKey("cardId")) {
            context.put("cardId", toLong(payload.get("cardId")));
        }
        if (payload.containsKey("suggestedNextStep")) {
            context.put("suggestedNextStep", payload.get("suggestedNextStep"));
        }

        if (targetType == ActionTargetType.RECOMMENDATION && targetId != null) {
            recommendationRepository.findByIdAndShop_ShopId(targetId, shopId)
                    .ifPresent(recommendation -> populateRecommendationContext(context, recommendation));
        } else if ((targetType == ActionTargetType.CARD || payload.containsKey("cardId")) && toLong(context.getOrDefault("cardId", targetId)) != null) {
            Long cardId = toLong(context.getOrDefault("cardId", targetId));
            cardRepository.findById(cardId).ifPresent(card -> populateCardContext(context, card));
        }

        if (!context.containsKey("productTitle") && payload.containsKey("productTitle")) {
            context.put("productTitle", payload.get("productTitle"));
        }
        if (!context.containsKey("sequencingReason")) {
            Object planningSummary = actionPlanningSummaryFor(actionType, payload);
            if (planningSummary != null) {
                context.put("sequencingReason", planningSummary);
            }
        }
        return context;
    }

    private Object actionPlanningSummaryFor(ActionType actionType, Map<String, Object> payload) {
        if (payload.containsKey("problemType")) {
            return "Sequenced to address " + humanizeEnum(String.valueOf(payload.get("problemType"))) + " before broader follow-up work.";
        }
        return switch (actionType) {
            case PREPARE_LISTING_UPDATE -> "Listing-quality work should happen before promotion when content readiness is weak.";
            case PREPARE_ADS_STRATEGY -> "Ads preparation is sequenced behind merchandising and readiness checks.";
            case RUN_AI_ANALYSIS -> "Further analysis is deferred until clearer blocking work is prepared.";
            case REFRESH_SYNC -> "Fresh persisted data is needed before higher-confidence decisions.";
            default -> null;
        };
    }

    private void populateRecommendationContext(Map<String, Object> context, WbRecommendationEntity recommendation) {
        context.put("linkedRecommendationId", recommendation.getId());
        context.put("linkedRecommendationIntent", recommendation.getIntent().name());
        if (recommendation.getSkuProblem() != null) {
            populateProblemContext(context, recommendation.getSkuProblem());
        } else if (recommendation.getProblemType() != null) {
            context.put("linkedProblemType", recommendation.getProblemType().name());
        }
        if (recommendation.getNmId() != null) {
            context.put("nmId", recommendation.getNmId());
        }
        if (recommendation.getCardId() != null) {
            context.put("cardId", recommendation.getCardId());
        }
        if (recommendation.getCardId() != null) {
            cardRepository.findById(recommendation.getCardId()).ifPresent(card -> populateCardContext(context, card));
        } else if (recommendation.getNmId() != null) {
            cardRepository.findByShop_ShopIdAndNmId(recommendation.getShop().getShopId(), recommendation.getNmId())
                    .ifPresent(card -> populateCardContext(context, card));
        }
        context.putIfAbsent("suggestedNextStep", recommendation.getSuggestedAction());
    }

    private void populateProblemContext(Map<String, Object> context, WbSkuProblemEntity problem) {
        context.put("linkedProblemId", problem.getId());
        context.put("linkedProblemType", problem.getProblemType().name());
        context.put("linkedProblemStatus", problem.getStatus().name());
        context.put("nmId", problem.getNmId());
        if (problem.getCard() != null) {
            populateCardContext(context, problem.getCard());
        }
        context.putIfAbsent("suggestedNextStep", problem.getSuggestedAction());
    }

    private void populateCardContext(Map<String, Object> context, WbCardEntity card) {
        context.put("cardId", card.getId());
        context.put("nmId", card.getNmId());
        context.put("productTitle", card.getTitle());
        context.put("brand", card.getBrand());
        context.put("subjectName", card.getSubjectName());
    }

    private Long toLong(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Number number) {
            return number.longValue();
        }
        try {
            return Long.parseLong(String.valueOf(value));
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private Integer toInteger(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Number number) {
            return number.intValue();
        }
        try {
            return Integer.parseInt(String.valueOf(value));
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private String toStringValue(Object value) {
        return value == null ? null : String.valueOf(value);
    }

    private record ActionDefinition(
            ActionPlanIntent intent,
            ActionTargetType targetType,
            Long targetId,
            String title,
            String reasonSummary,
            Map<String, Object> payload,
            ActionPlanRiskLevel riskLevel
    ) {
    }
}
