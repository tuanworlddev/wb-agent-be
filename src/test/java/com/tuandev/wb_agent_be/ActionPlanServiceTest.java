package com.tuandev.wb_agent_be;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tuandev.wb_agent_be.domain.dto.action.ActionPlanCreateRequest;
import com.tuandev.wb_agent_be.domain.dto.action.ActionPlanResponse;
import com.tuandev.wb_agent_be.domain.dto.ai.AiAnalyzeRequest;
import com.tuandev.wb_agent_be.domain.entity.ActionPlanStatus;
import com.tuandev.wb_agent_be.domain.entity.ActionPlanRiskLevel;
import com.tuandev.wb_agent_be.domain.entity.ActionExecutionMode;
import com.tuandev.wb_agent_be.domain.entity.ActionType;
import com.tuandev.wb_agent_be.domain.entity.AiAnalysisIntent;
import com.tuandev.wb_agent_be.domain.entity.RecommendationStatus;
import com.tuandev.wb_agent_be.domain.entity.ShopStatus;
import com.tuandev.wb_agent_be.domain.entity.WbActionPlanEntity;
import com.tuandev.wb_agent_be.domain.entity.WbRecommendationEntity;
import com.tuandev.wb_agent_be.domain.entity.WbShopEntity;
import com.tuandev.wb_agent_be.domain.repository.WbActionPlanRepository;
import com.tuandev.wb_agent_be.domain.repository.WbCardRepository;
import com.tuandev.wb_agent_be.domain.repository.WbRecommendationRepository;
import com.tuandev.wb_agent_be.service.ActionPlanService;
import com.tuandev.wb_agent_be.service.ActionPlanningService;
import com.tuandev.wb_agent_be.service.ActionOutcomeService;
import com.tuandev.wb_agent_be.service.AutopilotPolicyDecision;
import com.tuandev.wb_agent_be.service.AutopilotPolicyService;
import com.tuandev.wb_agent_be.service.AiOrchestratorService;
import com.tuandev.wb_agent_be.service.RecommendationService;
import com.tuandev.wb_agent_be.service.SafeWriteActionService;
import com.tuandev.wb_agent_be.service.ShopService;
import com.tuandev.wb_agent_be.service.ShopSyncOrchestratorService;
import com.tuandev.wb_agent_be.domain.entity.AutopilotPolicyDomain;
import com.tuandev.wb_agent_be.domain.entity.AutopilotPolicySource;
import com.tuandev.wb_agent_be.domain.entity.AutopilotTier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.server.ResponseStatusException;

import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ActionPlanServiceTest {

    @Mock
    private ShopService shopService;

    @Mock
    private ShopSyncOrchestratorService shopSyncOrchestratorService;

    @Mock
    private AiOrchestratorService aiOrchestratorService;

    @Mock
    private RecommendationService recommendationService;
    @Mock
    private SafeWriteActionService safeWriteActionService;
    @Mock
    private ActionOutcomeService actionOutcomeService;
    @Mock
    private AutopilotPolicyService autopilotPolicyService;
    @Mock
    private ActionPlanningService actionPlanningService;

    @Mock
    private WbActionPlanRepository actionPlanRepository;

    @Mock
    private WbRecommendationRepository recommendationRepository;

    @Mock
    private WbCardRepository cardRepository;

    private ActionPlanService service;
    private WbShopEntity shop;

    @BeforeEach
    void setUp() {
        service = new ActionPlanService(
                shopService,
                shopSyncOrchestratorService,
                aiOrchestratorService,
                recommendationService,
                safeWriteActionService,
                actionOutcomeService,
                autopilotPolicyService,
                actionPlanningService,
                actionPlanRepository,
                recommendationRepository,
                cardRepository,
                new ObjectMapper()
        );

        shop = WbShopEntity.builder()
                .shopId(7L)
                .name("Action Shop")
                .status(ShopStatus.ACTIVE)
                .build();

        lenient().when(shopService.getOwnedShopOrThrow(11L, 7L)).thenReturn(shop);
        stubDecision(ActionType.REFRESH_SYNC, ActionPlanRiskLevel.LOW, ActionExecutionMode.AUTO_EXECUTABLE, AutopilotTier.AUTO_EXECUTE, AutopilotPolicySource.ACTION_TYPE_AUTO_EXECUTE);
        stubDecision(ActionType.RUN_AI_ANALYSIS, ActionPlanRiskLevel.MEDIUM, ActionExecutionMode.APPROVAL_REQUIRED, AutopilotTier.APPROVAL_REQUIRED, AutopilotPolicySource.RISK_LEVEL_APPROVAL_REQUIRED);
        stubDecision(ActionType.PREPARE_LISTING_UPDATE, ActionPlanRiskLevel.MEDIUM, ActionExecutionMode.MANUAL_ONLY, AutopilotTier.MANUAL_ONLY, AutopilotPolicySource.BACKEND_EXECUTION_CAPABILITY);
        stubDecision(ActionType.PREPARE_ADS_STRATEGY, ActionPlanRiskLevel.HIGH, ActionExecutionMode.MANUAL_ONLY, AutopilotTier.MANUAL_ONLY, AutopilotPolicySource.BACKEND_EXECUTION_CAPABILITY);
        stubDecision(ActionType.PREPARE_REPLY_DRAFT, ActionPlanRiskLevel.LOW, ActionExecutionMode.MANUAL_ONLY, AutopilotTier.MANUAL_ONLY, AutopilotPolicySource.BACKEND_EXECUTION_CAPABILITY);
        stubDecision(ActionType.ACK_RECOMMENDATION, ActionPlanRiskLevel.LOW, ActionExecutionMode.APPROVAL_REQUIRED, AutopilotTier.APPROVAL_REQUIRED, AutopilotPolicySource.ACTION_TYPE_APPROVAL_REQUIRED);
        stubDecision(ActionType.CREATE_SELLER_TAG, ActionPlanRiskLevel.LOW, ActionExecutionMode.APPROVAL_REQUIRED, AutopilotTier.APPROVAL_REQUIRED, AutopilotPolicySource.ACTION_TYPE_APPROVAL_REQUIRED);
        stubDecision(ActionType.UPDATE_CARD_DESCRIPTION, ActionPlanRiskLevel.MEDIUM, ActionExecutionMode.APPROVAL_REQUIRED, AutopilotTier.APPROVAL_REQUIRED, AutopilotPolicySource.RISK_LEVEL_APPROVAL_REQUIRED);
        stubDecision(ActionType.UPDATE_SELLER_TAG, ActionPlanRiskLevel.LOW, ActionExecutionMode.APPROVAL_REQUIRED, AutopilotTier.APPROVAL_REQUIRED, AutopilotPolicySource.ACTION_TYPE_APPROVAL_REQUIRED);
        stubDecision(ActionType.DELETE_SELLER_TAG, ActionPlanRiskLevel.LOW, ActionExecutionMode.APPROVAL_REQUIRED, AutopilotTier.APPROVAL_REQUIRED, AutopilotPolicySource.ACTION_TYPE_APPROVAL_REQUIRED);
        lenient().when(actionPlanningService.planStandaloneAction(any(), any(), any()))
                .thenReturn(standalonePlanningDetails());

        AtomicLong ids = new AtomicLong(1L);
        lenient().when(actionPlanRepository.save(any(WbActionPlanEntity.class))).thenAnswer(invocation -> {
            WbActionPlanEntity actionPlan = invocation.getArgument(0);
            if (actionPlan.getId() == null) {
                actionPlan.setId(ids.getAndIncrement());
            }
            if (actionPlan.getCreatedAt() == null) {
                actionPlan.setCreatedAt(OffsetDateTime.now());
            }
            if (actionPlan.getUpdatedAt() == null) {
                actionPlan.setUpdatedAt(actionPlan.getCreatedAt());
            }
            return actionPlan;
        });
    }

    @Test
    void createActionPlan_buildsPendingApprovalSyncAction() {
        ActionPlanResponse response = service.createActionPlan(
                11L,
                7L,
                new ActionPlanCreateRequest(ActionType.REFRESH_SYNC, 7L, Map.of("scope", "dashboard"))
        );

        assertEquals(ActionPlanStatus.PENDING_APPROVAL, response.status());
        assertEquals(ActionType.REFRESH_SYNC, response.actionType());
        assertEquals("dashboard", response.proposedPayload().get("scope"));
        assertEquals("Refresh dashboard data", response.title());
        assertEquals(ActionExecutionMode.AUTO_EXECUTABLE, response.executionMode());
        assertEquals(60, response.planningDetails().get("preparationPriorityScore"));
    }

    @Test
    void createActionPlan_lowRiskActionRequiresApprovalWhenPolicyDisallowsAutoExecution() {
        stubDecision(ActionType.REFRESH_SYNC, ActionPlanRiskLevel.LOW, ActionExecutionMode.APPROVAL_REQUIRED, AutopilotTier.APPROVAL_REQUIRED, AutopilotPolicySource.DEFAULT_APPROVAL_POLICY);

        ActionPlanResponse response = service.createActionPlan(
                11L,
                7L,
                new ActionPlanCreateRequest(ActionType.REFRESH_SYNC, 7L, Map.of("scope", "dashboard"))
        );

        assertEquals(ActionExecutionMode.APPROVAL_REQUIRED, response.executionMode());
    }

    @Test
    void createActionPlan_mediumRiskActionNeverBecomesAutoExecutable() {
        ActionPlanResponse response = service.createActionPlan(
                11L,
                7L,
                new ActionPlanCreateRequest(ActionType.RUN_AI_ANALYSIS, 7L, Map.of(
                        "intent", "INVENTORY_HEALTH",
                        "windowDays", 14,
                        "limit", 5,
                        "filters", Map.of()
                ))
        );

        assertEquals(ActionPlanRiskLevel.MEDIUM, response.riskLevel());
        assertEquals(ActionExecutionMode.APPROVAL_REQUIRED, response.executionMode());
    }

    @Test
    void createActionPlan_validatesCreateSellerTagPayload() {
        when(safeWriteActionService.validateAndNormalize(eq(ActionType.CREATE_SELLER_TAG), any()))
                .thenReturn(Map.of("tagName", "Restock", "tagColor", "DEF1DD"));

        ActionPlanResponse response = service.createActionPlan(
                11L,
                7L,
                new ActionPlanCreateRequest(ActionType.CREATE_SELLER_TAG, null, Map.of("tagName", "Restock", "tagColor", "DEF1DD"))
        );

        assertEquals(ActionPlanStatus.PENDING_APPROVAL, response.status());
        assertEquals(ActionType.CREATE_SELLER_TAG, response.actionType());
        assertEquals("Restock", response.proposedPayload().get("tagName"));
        assertEquals("DEF1DD", response.proposedPayload().get("tagColor"));
    }

    @Test
    void createActionPlan_validatesUpdateSellerTagPayload() {
        when(safeWriteActionService.validateAndNormalize(eq(ActionType.UPDATE_SELLER_TAG), any()))
                .thenReturn(Map.of("tagId", 91L, "tagName", "Restock Updated", "tagColor", "E4EAFF", "expectedCurrentName", "Restock"));

        ActionPlanResponse response = service.createActionPlan(
                11L,
                7L,
                new ActionPlanCreateRequest(ActionType.UPDATE_SELLER_TAG, null, Map.of(
                        "tagId", 91L,
                        "tagName", "Restock Updated",
                        "tagColor", "E4EAFF",
                        "expectedCurrentName", "Restock"
                ))
        );

        assertEquals(ActionPlanStatus.PENDING_APPROVAL, response.status());
        assertEquals(ActionType.UPDATE_SELLER_TAG, response.actionType());
        assertEquals(91L, response.proposedPayload().get("tagId"));
        assertEquals("Restock Updated", response.proposedPayload().get("tagName"));
    }

    @Test
    void createActionPlan_validatesUpdateCardDescriptionPayload() {
        when(cardRepository.findByIdAndShop_ShopId(55L, 7L)).thenReturn(Optional.of(new com.tuandev.wb_agent_be.domain.entity.WbCardEntity() {{
            setId(55L);
            setNmId(6001L);
            setTitle("Description Candidate");
            setDescription("Original description.");
            setShop(shop);
        }}));
        when(safeWriteActionService.validateAndNormalize(eq(ActionType.UPDATE_CARD_DESCRIPTION), any()))
                .thenReturn(Map.of(
                        "cardId", 55L,
                        "nmId", 6001L,
                        "newDescription", "Original description plus proof.",
                        "expectedCurrentDescriptionHash", "abc"
                ));

        ActionPlanResponse response = service.createActionPlan(
                11L,
                7L,
                new ActionPlanCreateRequest(ActionType.UPDATE_CARD_DESCRIPTION, 55L, Map.of(
                        "newDescription", "Original description plus proof."
                ))
        );

        assertEquals(ActionType.UPDATE_CARD_DESCRIPTION, response.actionType());
        assertEquals(ActionPlanRiskLevel.MEDIUM, response.riskLevel());
        assertEquals(ActionExecutionMode.APPROVAL_REQUIRED, response.executionMode());
        assertEquals("Original description plus proof.", response.proposedPayload().get("newDescription"));
    }

    @Test
    void approveActionPlan_executesAiAnalysisAndMarksExecuted() {
        WbActionPlanEntity actionPlan = actionPlan(ActionType.RUN_AI_ANALYSIS, 99L);
        actionPlan.setProposedPayload(Map.of("intent", "INVENTORY_HEALTH", "windowDays", 14, "limit", 5, "filters", Map.of()));
        when(actionPlanRepository.findByIdAndShop_ShopId(99L, 7L)).thenReturn(Optional.of(actionPlan));

        ActionPlanResponse response = service.approveActionPlan(11L, 7L, 99L);

        assertEquals(ActionPlanStatus.EXECUTED, response.status());
        assertNotNull(response.approvedAt());
        assertNotNull(response.executedAt());
        ArgumentCaptor<AiAnalyzeRequest> captor = ArgumentCaptor.forClass(AiAnalyzeRequest.class);
        verify(aiOrchestratorService).analyzeShop(eq(11L), eq(7L), captor.capture());
        assertEquals(AiAnalysisIntent.INVENTORY_HEALTH, captor.getValue().getIntent());
        assertEquals(14, captor.getValue().getWindowDays());
    }

    @Test
    void approveActionPlan_executesSafeWriteActionAndStoresAuditDetails() {
        WbActionPlanEntity actionPlan = actionPlan(ActionType.CREATE_SELLER_TAG, 103L);
        actionPlan.setIntent(com.tuandev.wb_agent_be.domain.entity.ActionPlanIntent.LISTING_OPTIMIZATION);
        actionPlan.setProposedPayload(Map.of("tagName", "Restock", "tagColor", "DEF1DD"));
        when(actionPlanRepository.findByIdAndShop_ShopId(103L, 7L)).thenReturn(Optional.of(actionPlan));
        when(safeWriteActionService.executeApprovedWriteAction(actionPlan)).thenReturn(Map.of(
                "operation", "CREATE_SELLER_TAG",
                "writeApplied", true,
                "responseSummary", Map.of("resolvedTagId", 91L)
        ));

        ActionPlanResponse response = service.approveActionPlan(11L, 7L, 103L);

        assertEquals(ActionPlanStatus.EXECUTED, response.status());
        assertEquals(11L, response.approvedByUserId());
        assertEquals("CREATE_SELLER_TAG", response.executionDetails().get("operation"));
        assertEquals(Boolean.TRUE, response.executionDetails().get("writeApplied"));
        verify(safeWriteActionService).executeApprovedWriteAction(actionPlan);
    }

    @Test
    void approveActionPlan_executesUpdateSellerTagAndStoresBeforeAfterAudit() {
        WbActionPlanEntity actionPlan = actionPlan(ActionType.UPDATE_SELLER_TAG, 104L);
        actionPlan.setIntent(com.tuandev.wb_agent_be.domain.entity.ActionPlanIntent.LISTING_OPTIMIZATION);
        actionPlan.setProposedPayload(Map.of("tagId", 91L, "tagName", "Restock Updated", "tagColor", "E4EAFF"));
        when(actionPlanRepository.findByIdAndShop_ShopId(104L, 7L)).thenReturn(Optional.of(actionPlan));
        when(safeWriteActionService.executeApprovedWriteAction(actionPlan)).thenReturn(Map.of(
                "operation", "UPDATE_SELLER_TAG",
                "writeApplied", true,
                "responseSummary", Map.of("updatedTagId", 91L, "beforeTagName", "Restock", "afterTagName", "Restock Updated")
        ));

        ActionPlanResponse response = service.approveActionPlan(11L, 7L, 104L);

        assertEquals(ActionPlanStatus.EXECUTED, response.status());
        assertEquals(11L, response.approvedByUserId());
        assertEquals("UPDATE_SELLER_TAG", response.executionDetails().get("operation"));
        verify(safeWriteActionService).executeApprovedWriteAction(actionPlan);
    }

    @Test
    void approveActionPlan_executesUpdateCardDescriptionAndStoresBeforeAfterAudit() {
        WbActionPlanEntity actionPlan = actionPlan(ActionType.UPDATE_CARD_DESCRIPTION, 105L);
        actionPlan.setIntent(com.tuandev.wb_agent_be.domain.entity.ActionPlanIntent.LISTING_OPTIMIZATION);
        actionPlan.setTargetType(com.tuandev.wb_agent_be.domain.entity.ActionTargetType.CARD);
        actionPlan.setTargetId(55L);
        actionPlan.setRiskLevel(ActionPlanRiskLevel.MEDIUM);
        actionPlan.setProposedPayload(Map.of(
                "cardId", 55L,
                "nmId", 6001L,
                "newDescription", "Original description plus proof.",
                "expectedCurrentDescriptionHash", "abc"
        ));
        when(actionPlanRepository.findByIdAndShop_ShopId(105L, 7L)).thenReturn(Optional.of(actionPlan));
        when(safeWriteActionService.executeApprovedWriteAction(actionPlan)).thenReturn(Map.of(
                "operation", "UPDATE_CARD_DESCRIPTION",
                "writeApplied", true,
                "responseSummary", Map.of("cardId", 55L, "beforeDescriptionHash", "before", "afterDescriptionHash", "after")
        ));

        ActionPlanResponse response = service.approveActionPlan(11L, 7L, 105L);

        assertEquals(ActionPlanStatus.EXECUTED, response.status());
        assertEquals("UPDATE_CARD_DESCRIPTION", response.executionDetails().get("operation"));
        verify(safeWriteActionService).executeApprovedWriteAction(actionPlan);
    }

    @Test
    void approveActionPlan_marksFailedWhenExecutionThrows() {
        WbActionPlanEntity actionPlan = actionPlan(ActionType.REFRESH_SYNC, 101L);
        actionPlan.setProposedPayload(Map.of("scope", "dashboard"));
        when(actionPlanRepository.findByIdAndShop_ShopId(101L, 7L)).thenReturn(Optional.of(actionPlan));
        doThrow(new ResponseStatusException(org.springframework.http.HttpStatus.BAD_GATEWAY, "sync unavailable"))
                .when(shopSyncOrchestratorService).refreshForPage(11L, 7L, "dashboard");

        ActionPlanResponse response = service.approveActionPlan(11L, 7L, 101L);

        assertEquals(ActionPlanStatus.FAILED, response.status());
        assertEquals("sync unavailable", response.failureReason());
    }

    @Test
    void approveActionPlan_keepsPrepareActionApprovedWithoutExecution() {
        when(cardRepository.findByIdAndShop_ShopId(33L, 7L)).thenReturn(Optional.of(new com.tuandev.wb_agent_be.domain.entity.WbCardEntity() {{
            setId(33L);
            setNmId(5001L);
            setTitle("Listing Candidate");
            setShop(shop);
        }}));
        ActionPlanResponse created = service.createActionPlan(
                11L,
                7L,
                new ActionPlanCreateRequest(ActionType.PREPARE_LISTING_UPDATE, 33L, Map.of())
        );
        WbActionPlanEntity actionPlan = actionPlan(ActionType.PREPARE_LISTING_UPDATE, created.id());
        actionPlan.setTargetId(33L);
        actionPlan.setTargetType(com.tuandev.wb_agent_be.domain.entity.ActionTargetType.CARD);
        when(actionPlanRepository.findByIdAndShop_ShopId(created.id(), 7L)).thenReturn(Optional.of(actionPlan));

        ActionPlanResponse response = service.approveActionPlan(11L, 7L, created.id());

        assertEquals(ActionPlanStatus.APPROVED, response.status());
        verify(aiOrchestratorService, org.mockito.Mockito.never()).analyzeShop(any(), any(), any());
    }

    @Test
    void completeActionPlan_marksApprovedPrepareActionCompleted() {
        WbActionPlanEntity actionPlan = actionPlan(ActionType.PREPARE_LISTING_UPDATE, 106L);
        actionPlan.setStatus(ActionPlanStatus.APPROVED);
        actionPlan.setTargetType(com.tuandev.wb_agent_be.domain.entity.ActionTargetType.CARD);
        actionPlan.setTargetId(33L);
        when(actionPlanRepository.findByIdAndShop_ShopId(106L, 7L)).thenReturn(Optional.of(actionPlan));

        ActionPlanResponse response = service.completeActionPlan(11L, 7L, 106L);

        assertEquals(ActionPlanStatus.COMPLETED, response.status());
        assertEquals("SELLER_CONFIRMED", response.executionDetails().get("completionMode"));
    }

    @Test
    void completeActionPlan_rejectsExecutableActions() {
        WbActionPlanEntity actionPlan = actionPlan(ActionType.REFRESH_SYNC, 107L);
        actionPlan.setStatus(ActionPlanStatus.APPROVED);
        when(actionPlanRepository.findByIdAndShop_ShopId(107L, 7L)).thenReturn(Optional.of(actionPlan));

        assertThrows(ResponseStatusException.class, () -> service.completeActionPlan(11L, 7L, 107L));
    }

    @Test
    void createAckRecommendationAction_requiresOpenRecommendation() {
        WbRecommendationEntity recommendation = new WbRecommendationEntity();
        recommendation.setId(44L);
        recommendation.setStatus(RecommendationStatus.OPEN);
        recommendation.setTitle("Acknowledge me");
        recommendation.setIntent(AiAnalysisIntent.SLOW_MOVERS);
        recommendation.setNmId(5001L);
        recommendation.setCardId(33L);
        when(recommendationRepository.findByIdAndShop_ShopId(44L, 7L)).thenReturn(Optional.of(recommendation));
        when(cardRepository.findById(33L)).thenReturn(Optional.of(new com.tuandev.wb_agent_be.domain.entity.WbCardEntity() {{
            setId(33L);
            setNmId(5001L);
            setTitle("Listing Candidate");
            setBrand("Brand");
            setSubjectName("Subject");
            setShop(shop);
        }}));

        ActionPlanResponse response = service.createActionPlan(
                11L,
                7L,
                new ActionPlanCreateRequest(ActionType.ACK_RECOMMENDATION, 44L, Map.of())
        );

        assertEquals(ActionType.ACK_RECOMMENDATION, response.actionType());
        assertEquals(ActionPlanStatus.PENDING_APPROVAL, response.status());
        assertEquals(44L, response.linkedRecommendationId());
        assertEquals("SLOW_MOVERS", response.linkedRecommendationIntent());
        assertEquals(5001L, response.nmId());
    }

    @Test
    void rejectActionPlan_onlyAllowsPendingPlans() {
        WbActionPlanEntity actionPlan = actionPlan(ActionType.REFRESH_SYNC, 88L);
        actionPlan.setStatus(ActionPlanStatus.EXECUTED);
        when(actionPlanRepository.findByIdAndShop_ShopId(88L, 7L)).thenReturn(Optional.of(actionPlan));

        assertThrows(ResponseStatusException.class, () -> service.rejectActionPlan(11L, 7L, 88L));
    }

    @Test
    void createAndAutoExecuteSystemActionPlan_executesSafeRefreshAction() {
        WbActionPlanEntity actionPlan = service.createAndAutoExecuteSystemActionPlan(
                shop,
                com.tuandev.wb_agent_be.domain.entity.ActionPlanIntent.SYNC_OPERATIONS,
                ActionType.REFRESH_SYNC,
                com.tuandev.wb_agent_be.domain.entity.ActionTargetType.SHOP,
                shop.getShopId(),
                "Monitoring refresh",
                "Refresh stale data",
                Map.of("scope", "dashboard"),
                com.tuandev.wb_agent_be.domain.entity.ActionPlanRiskLevel.LOW
        );

        assertEquals(ActionPlanStatus.EXECUTED, actionPlan.getStatus());
        assertEquals(ActionExecutionMode.AUTO_EXECUTABLE, actionPlan.getExecutionMode());
        assertEquals("Auto-execute decision", actionPlan.getExecutionDetails().get("automationReason"));
        assertEquals("ACTION_TYPE_AUTO_EXECUTE", actionPlan.getExecutionDetails().get("policySource"));
        verify(shopSyncOrchestratorService).refreshForShop(7L, "dashboard");
    }

    @Test
    void createAndAutoExecuteSystemActionPlan_leavesPrepareActionPendingApproval() {
        WbActionPlanEntity actionPlan = service.createAndAutoExecuteSystemActionPlan(
                shop,
                com.tuandev.wb_agent_be.domain.entity.ActionPlanIntent.LISTING_OPTIMIZATION,
                ActionType.PREPARE_LISTING_UPDATE,
                com.tuandev.wb_agent_be.domain.entity.ActionTargetType.CARD,
                33L,
                "Prepare listing draft",
                "Draft only",
                Map.of("cardId", 33L),
                com.tuandev.wb_agent_be.domain.entity.ActionPlanRiskLevel.MEDIUM
        );

        assertEquals(ActionPlanStatus.PENDING_APPROVAL, actionPlan.getStatus());
        verify(aiOrchestratorService, org.mockito.Mockito.never()).analyzeShopInternal(any(), any());
        verify(shopSyncOrchestratorService, org.mockito.Mockito.never()).refreshForShop(any(), any());
    }

    private WbActionPlanEntity actionPlan(ActionType actionType, Long id) {
        WbActionPlanEntity actionPlan = new WbActionPlanEntity();
        actionPlan.setId(id);
        actionPlan.setShop(shop);
        actionPlan.setSourceType(com.tuandev.wb_agent_be.domain.entity.ActionPlanSourceType.OPERATOR);
        actionPlan.setIntent(com.tuandev.wb_agent_be.domain.entity.ActionPlanIntent.SYNC_OPERATIONS);
        actionPlan.setActionType(actionType);
        actionPlan.setTargetType(com.tuandev.wb_agent_be.domain.entity.ActionTargetType.SHOP);
        actionPlan.setTargetId(shop.getShopId());
        actionPlan.setTitle("Action");
        actionPlan.setReasonSummary("Reason");
        actionPlan.setProposedPayload(Map.of());
        actionPlan.setRiskLevel(com.tuandev.wb_agent_be.domain.entity.ActionPlanRiskLevel.LOW);
        actionPlan.setStatus(ActionPlanStatus.PENDING_APPROVAL);
        actionPlan.setCreatedAt(OffsetDateTime.parse("2026-03-30T01:00:00Z"));
        actionPlan.setUpdatedAt(OffsetDateTime.parse("2026-03-30T01:00:00Z"));
        return actionPlan;
    }

    private void stubDecision(ActionType actionType,
                              ActionPlanRiskLevel riskLevel,
                              ActionExecutionMode executionMode,
                              AutopilotTier tier,
                              AutopilotPolicySource source) {
        lenient().when(autopilotPolicyService.resolve(actionType, riskLevel)).thenReturn(new AutopilotPolicyDecision(
                tier,
                executionMode,
                switch (actionType) {
                    case REFRESH_SYNC, RUN_AI_ANALYSIS -> AutopilotPolicyDomain.SAFE_SYNC_ANALYSIS;
                    case ACK_RECOMMENDATION -> AutopilotPolicyDomain.SAFE_INTERNAL_RECOMPUTE;
                    case CREATE_SELLER_TAG, ASSIGN_SELLER_TAG_TO_CARD, UPDATE_CARD_DESCRIPTION, UPDATE_SELLER_TAG, DELETE_SELLER_TAG -> AutopilotPolicyDomain.SAFE_WRITE_ACTIONS;
                    case PREPARE_LISTING_UPDATE, PREPARE_ADS_STRATEGY, PREPARE_REPLY_DRAFT -> AutopilotPolicyDomain.MANUAL_PREPARATION;
                },
                source,
                executionMode == ActionExecutionMode.AUTO_EXECUTABLE ? "Auto-execute decision" : "Approval or manual policy decision",
                true,
                executionMode == ActionExecutionMode.AUTO_EXECUTABLE
                ));
    }

    private Map<String, Object> standalonePlanningDetails() {
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("preparationPriorityScore", 60);
        details.put("sequencingOrder", 1);
        details.put("prerequisiteHint", "Seller approval is required before this action can execute.");
        details.put("deferHint", null);
        details.put("planningInfluenceSummary", "Standalone action preparation is driven by action type, risk, and current autopilot policy.");
        details.put("planningSignalCount", 3);
        details.put("planningSignalGroups", java.util.List.of("action_type", "risk", "policy"));
        return details;
    }
}
