package com.tuandev.wb_agent_be;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tuandev.wb_agent_be.domain.dto.action.ActionPlanCreateRequest;
import com.tuandev.wb_agent_be.domain.entity.ActionPlanIntent;
import com.tuandev.wb_agent_be.domain.entity.ActionPlanRiskLevel;
import com.tuandev.wb_agent_be.domain.entity.ActionPlanStatus;
import com.tuandev.wb_agent_be.domain.entity.ActionExecutionMode;
import com.tuandev.wb_agent_be.domain.entity.ActionType;
import com.tuandev.wb_agent_be.domain.entity.AiAnalysisIntent;
import com.tuandev.wb_agent_be.domain.entity.AiAnalysisStatus;
import com.tuandev.wb_agent_be.domain.entity.AiRiskLevel;
import com.tuandev.wb_agent_be.domain.entity.RecommendationPriority;
import com.tuandev.wb_agent_be.domain.entity.RecommendationStatus;
import com.tuandev.wb_agent_be.domain.entity.ShopStatus;
import com.tuandev.wb_agent_be.domain.entity.UserRole;
import com.tuandev.wb_agent_be.domain.entity.UserStatus;
import com.tuandev.wb_agent_be.domain.entity.WbActionPlanEntity;
import com.tuandev.wb_agent_be.domain.entity.WbAiAnalysisRequestEntity;
import com.tuandev.wb_agent_be.domain.entity.WbAiRecommendationEntity;
import com.tuandev.wb_agent_be.domain.entity.WbCardEntity;
import com.tuandev.wb_agent_be.domain.entity.WbRecommendationEntity;
import com.tuandev.wb_agent_be.domain.entity.WbShopEntity;
import com.tuandev.wb_agent_be.domain.entity.WbUserEntity;
import com.tuandev.wb_agent_be.domain.repository.WbActionPlanRepository;
import com.tuandev.wb_agent_be.domain.repository.WbAiAnalysisRequestRepository;
import com.tuandev.wb_agent_be.domain.repository.WbAiRecommendationRepository;
import com.tuandev.wb_agent_be.domain.repository.WbCardRepository;
import com.tuandev.wb_agent_be.domain.repository.WbRecommendationRepository;
import com.tuandev.wb_agent_be.domain.repository.WbShopRepository;
import com.tuandev.wb_agent_be.domain.repository.WbUserRepository;
import com.tuandev.wb_agent_be.security.JwtUtils;
import com.tuandev.wb_agent_be.service.SafeWriteActionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ActionPlanApiIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private WbUserRepository userRepository;

    @Autowired
    private WbShopRepository shopRepository;

    @Autowired
    private WbAiAnalysisRequestRepository analysisRequestRepository;

    @Autowired
    private WbAiRecommendationRepository aiRecommendationRepository;

    @Autowired
    private WbCardRepository cardRepository;

    @Autowired
    private WbRecommendationRepository recommendationRepository;

    @Autowired
    private WbActionPlanRepository actionPlanRepository;

    @Autowired
    private JwtUtils jwtUtils;

    @MockitoBean
    private SafeWriteActionService safeWriteActionService;

    private String jwt;
    private Long shopId;
    private Long recommendationId;
    private Long ownerUserId;
    private WbCardEntity card;

    @BeforeEach
    void setUp() {
        actionPlanRepository.deleteAll();
        recommendationRepository.deleteAll();
        aiRecommendationRepository.deleteAll();
        analysisRequestRepository.deleteAll();
        cardRepository.deleteAll();
        shopRepository.deleteAll();
        userRepository.deleteAll();

        WbUserEntity user = userRepository.save(WbUserEntity.builder()
                .email("action-plan-owner@test.com")
                .passwordHash("hash")
                .role(UserRole.ROLE_SELLER)
                .status(UserStatus.ACTIVE)
                .build());
        ownerUserId = user.getUserId();
        jwt = jwtUtils.generateJwtToken(user.getEmail(), user.getUserId(), user.getRole().name());

        WbShopEntity shop = shopRepository.save(WbShopEntity.builder()
                .user(user)
                .name("Action Plan Shop")
                .status(ShopStatus.ACTIVE)
                .build());
        shopId = shop.getShopId();

        card = new WbCardEntity();
        card.setShop(shop);
        card.setNmId(2001001L);
        card.setImtId(3001001L);
        card.setVendorCode("VC-2001001");
        card.setTitle("Action Plan Test Card");
        card.setBrand("Brand");
        card.setDescription("Original product description.");
        card.setSubjectName("Category");
        card.setIsActive(true);
        card.setSyncedAt(OffsetDateTime.parse("2026-03-30T01:55:00Z"));
        card = cardRepository.save(card);

        WbAiAnalysisRequestEntity analysisRequest = new WbAiAnalysisRequestEntity();
        analysisRequest.setShop(shop);
        analysisRequest.setIntent(AiAnalysisIntent.INVENTORY_HEALTH);
        analysisRequest.setStatus(AiAnalysisStatus.COMPLETED);
        analysisRequest.setContextJson(Map.of("products", java.util.List.of()));
        analysisRequest.setRequestedAt(OffsetDateTime.parse("2026-03-30T02:00:00Z"));
        analysisRequest.setCompletedAt(OffsetDateTime.parse("2026-03-30T02:01:00Z"));
        analysisRequest = analysisRequestRepository.save(analysisRequest);

        WbAiRecommendationEntity aiRecommendation = new WbAiRecommendationEntity();
        aiRecommendation.setAnalysisRequest(analysisRequest);
        aiRecommendation.setShop(shop);
        aiRecommendation.setModelName("gemini-mock");
        aiRecommendation.setSummary("AI summary");
        aiRecommendation.setKeyFindings(java.util.List.of("Keep watching"));
        aiRecommendation.setReasons(java.util.List.of("Reason"));
        aiRecommendation.setSuggestedActions(java.util.List.of("Acknowledge"));
        aiRecommendation.setRiskLevel(AiRiskLevel.LOW);
        aiRecommendation.setRawResponse(Map.of("summary", "AI summary"));
        aiRecommendation.setGeneratedAt(OffsetDateTime.parse("2026-03-30T02:02:00Z"));
        aiRecommendation = aiRecommendationRepository.save(aiRecommendation);

        WbRecommendationEntity recommendation = new WbRecommendationEntity();
        recommendation.setShop(shop);
        recommendation.setAnalysisRequest(analysisRequest);
        recommendation.setAiRecommendation(aiRecommendation);
        recommendation.setIntent(AiAnalysisIntent.INVENTORY_HEALTH);
        recommendation.setPriority(RecommendationPriority.HIGH);
        recommendation.setRiskLevel(AiRiskLevel.LOW);
        recommendation.setStatus(RecommendationStatus.OPEN);
        recommendation.setTitle("Open recommendation");
        recommendation.setSummary("Summary");
        recommendation.setReason("Reason");
        recommendation.setSuggestedAction("Action");
        recommendation.setDedupeKey("dedupe");
        recommendation.setCreatedAt(OffsetDateTime.parse("2026-03-30T02:02:00Z"));
        recommendation.setUpdatedAt(OffsetDateTime.parse("2026-03-30T02:02:00Z"));
        recommendationId = recommendationRepository.save(recommendation).getId();
    }

    @Test
    void createListDetailAndRejectActionPlan() throws Exception {
        ActionPlanCreateRequest request = new ActionPlanCreateRequest(
                ActionType.RUN_AI_ANALYSIS,
                shopId,
                Map.of("intent", "INVENTORY_HEALTH", "windowDays", 14, "limit", 5, "filters", Map.of())
        );

        String createdJson = mockMvc.perform(post("/api/shops/{shopId}/action-plans", shopId)
                        .header("Authorization", "Bearer " + jwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status", is("PENDING_APPROVAL")))
                .andExpect(jsonPath("$.action_type", is("RUN_AI_ANALYSIS")))
                .andExpect(jsonPath("$.execution_mode", is("APPROVAL_REQUIRED")))
                .andExpect(jsonPath("$.policy_details.policySource", is("RISK_LEVEL_APPROVAL_REQUIRED")))
                .andExpect(jsonPath("$.planning_details.preparationPriorityScore").exists())
                .andExpect(jsonPath("$.planning_details.sequencingOrder", is(1)))
                .andReturn()
                .getResponse()
                .getContentAsString();

        Long actionPlanId = objectMapper.readTree(createdJson).get("id").asLong();

        mockMvc.perform(get("/api/shops/{shopId}/action-plans", shopId)
                        .header("Authorization", "Bearer " + jwt)
                        .param("intent", ActionPlanIntent.AI_ANALYSIS.name()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items", hasSize(1)))
                .andExpect(jsonPath("$.items[0].id", is(actionPlanId.intValue())));

        mockMvc.perform(get("/api/shops/{shopId}/action-plans/{actionPlanId}", shopId, actionPlanId)
                        .header("Authorization", "Bearer " + jwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id", is(actionPlanId.intValue())));

        mockMvc.perform(patch("/api/shops/{shopId}/action-plans/{actionPlanId}/dismiss", shopId, actionPlanId)
                        .header("Authorization", "Bearer " + jwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("REJECTED")));
    }

    @Test
    void approveAckRecommendation_executesAndUpdatesRecommendation() throws Exception {
        ActionPlanCreateRequest request = new ActionPlanCreateRequest(
                ActionType.ACK_RECOMMENDATION,
                recommendationId,
                Map.of()
        );

        String createdJson = mockMvc.perform(post("/api/shops/{shopId}/action-plans", shopId)
                        .header("Authorization", "Bearer " + jwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();

        Long actionPlanId = objectMapper.readTree(createdJson).get("id").asLong();

        mockMvc.perform(patch("/api/shops/{shopId}/action-plans/{actionPlanId}/approve", shopId, actionPlanId)
                        .header("Authorization", "Bearer " + jwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("EXECUTED")))
                .andExpect(jsonPath("$.executed_at").exists())
                .andExpect(jsonPath("$.linked_recommendation_id", is(recommendationId.intValue())))
                .andExpect(jsonPath("$.linked_recommendation_intent", is("INVENTORY_HEALTH")));

        WbRecommendationEntity savedRecommendation = recommendationRepository.findById(recommendationId).orElseThrow();
        WbActionPlanEntity savedActionPlan = actionPlanRepository.findById(actionPlanId).orElseThrow();
        assertEquals(RecommendationStatus.ACKNOWLEDGED, savedRecommendation.getStatus());
        assertEquals(ActionPlanStatus.EXECUTED, savedActionPlan.getStatus());
    }

    @Test
    void listActionPlans_supportsRiskLevelFiltering() throws Exception {
        WbActionPlanEntity highRiskPlan = new WbActionPlanEntity();
        highRiskPlan.setShop(shopRepository.findById(shopId).orElseThrow());
        highRiskPlan.setSourceType(com.tuandev.wb_agent_be.domain.entity.ActionPlanSourceType.OPERATOR);
        highRiskPlan.setIntent(ActionPlanIntent.ADS_STRATEGY);
        highRiskPlan.setActionType(ActionType.PREPARE_ADS_STRATEGY);
        highRiskPlan.setTargetType(com.tuandev.wb_agent_be.domain.entity.ActionTargetType.SHOP);
        highRiskPlan.setTargetId(shopId);
        highRiskPlan.setTitle("High risk action");
        highRiskPlan.setReasonSummary("Reason");
        highRiskPlan.setProposedPayload(Map.of("scope", "ads"));
        highRiskPlan.setRiskLevel(ActionPlanRiskLevel.HIGH);
        highRiskPlan.setStatus(ActionPlanStatus.PENDING_APPROVAL);
        highRiskPlan.setExecutionMode(ActionExecutionMode.APPROVAL_REQUIRED);
        highRiskPlan.setCreatedAt(OffsetDateTime.parse("2026-03-30T02:10:00Z"));
        highRiskPlan.setUpdatedAt(OffsetDateTime.parse("2026-03-30T02:10:00Z"));
        actionPlanRepository.save(highRiskPlan);

        mockMvc.perform(get("/api/shops/{shopId}/action-plans", shopId)
                        .header("Authorization", "Bearer " + jwt)
                        .param("riskLevel", ActionPlanRiskLevel.HIGH.name()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items", hasSize(1)))
                .andExpect(jsonPath("$.items[0].title", is("High risk action")))
                .andExpect(jsonPath("$.items[0].risk_level", is("HIGH")));
    }

    @Test
    void approveThenCompletePrepareOnlyAction_exposesSellerWorkflowContext() throws Exception {
        String createdJson = mockMvc.perform(post("/api/shops/{shopId}/action-plans", shopId)
                        .header("Authorization", "Bearer " + jwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ActionPlanCreateRequest(
                                ActionType.PREPARE_LISTING_UPDATE,
                                card.getId(),
                                Map.of()
                        ))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status", is("PENDING_APPROVAL")))
                .andExpect(jsonPath("$.nm_id", is(card.getNmId().intValue())))
                .andExpect(jsonPath("$.card_id", is(card.getId().intValue())))
                .andExpect(jsonPath("$.product_title", is("Action Plan Test Card")))
                .andReturn()
                .getResponse()
                .getContentAsString();

        Long actionPlanId = objectMapper.readTree(createdJson).get("id").asLong();

        mockMvc.perform(patch("/api/shops/{shopId}/action-plans/{actionPlanId}/approve", shopId, actionPlanId)
                        .header("Authorization", "Bearer " + jwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("APPROVED")));

        mockMvc.perform(patch("/api/shops/{shopId}/action-plans/{actionPlanId}/complete", shopId, actionPlanId)
                        .header("Authorization", "Bearer " + jwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("COMPLETED")))
                .andExpect(jsonPath("$.execution_details.completionMode", is("SELLER_CONFIRMED")));
    }

    @Test
    void createRefreshSyncAction_returnsAutoExecutableExecutionMode() throws Exception {
        mockMvc.perform(post("/api/shops/{shopId}/action-plans", shopId)
                        .header("Authorization", "Bearer " + jwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ActionPlanCreateRequest(
                                ActionType.REFRESH_SYNC,
                                shopId,
                                Map.of("scope", "dashboard")
                        ))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.action_type", is("REFRESH_SYNC")))
                .andExpect(jsonPath("$.execution_mode", is("AUTO_EXECUTABLE")))
                .andExpect(jsonPath("$.policy_details.policySource", is("ACTION_TYPE_AUTO_EXECUTE")));
    }

    @Test
    void listAndDetailExposeExecutionModeAndExecutionAuditForSellerApis() throws Exception {
        WbActionPlanEntity autoPlan = new WbActionPlanEntity();
        autoPlan.setShop(shopRepository.findById(shopId).orElseThrow());
        autoPlan.setSourceType(com.tuandev.wb_agent_be.domain.entity.ActionPlanSourceType.SYSTEM);
        autoPlan.setIntent(ActionPlanIntent.SYNC_OPERATIONS);
        autoPlan.setActionType(ActionType.REFRESH_SYNC);
        autoPlan.setTargetType(com.tuandev.wb_agent_be.domain.entity.ActionTargetType.SHOP);
        autoPlan.setTargetId(shopId);
        autoPlan.setTitle("Auto refresh");
        autoPlan.setReasonSummary("Monitoring auto-executed a safe refresh.");
        autoPlan.setProposedPayload(Map.of("scope", "inventory"));
        autoPlan.setRiskLevel(ActionPlanRiskLevel.LOW);
        autoPlan.setStatus(ActionPlanStatus.EXECUTED);
        autoPlan.setExecutionMode(ActionExecutionMode.AUTO_EXECUTABLE);
        autoPlan.setCreatedAt(OffsetDateTime.parse("2026-03-30T02:10:00Z"));
        autoPlan.setUpdatedAt(OffsetDateTime.parse("2026-03-30T02:10:10Z"));
        autoPlan.setApprovedAt(OffsetDateTime.parse("2026-03-30T02:10:05Z"));
        autoPlan.setExecutedAt(OffsetDateTime.parse("2026-03-30T02:10:10Z"));
        autoPlan.setExecutionDetails(Map.of(
                "automationReason", "Allowed by global auto-execute policy for low risk action",
                "policySource", "ACTION_TYPE_AUTO_EXECUTE"
        ));
        autoPlan.setPolicyDetails(Map.of(
                "autopilotTier", "AUTO_EXECUTE",
                "policySource", "ACTION_TYPE_AUTO_EXECUTE",
                "policyReason", "This low-risk action type is allowlisted for auto execution by admin policy within the backend safety ceiling.",
                "policyDomain", "SAFE_SYNC_ANALYSIS"
        ));
        autoPlan.setPlanningDetails(Map.of(
                "preparationPriorityScore", 68,
                "sequencingOrder", 1,
                "planningInfluenceSummary", "Standalone action preparation is driven by action type, risk, and current autopilot policy."
        ));
        autoPlan = actionPlanRepository.save(autoPlan);

        mockMvc.perform(get("/api/shops/{shopId}/action-plans", shopId)
                        .header("Authorization", "Bearer " + jwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].execution_mode", is("AUTO_EXECUTABLE")))
                .andExpect(jsonPath("$.items[0].execution_details.automationReason", is("Allowed by global auto-execute policy for low risk action")))
                .andExpect(jsonPath("$.items[0].execution_details.policySource", is("ACTION_TYPE_AUTO_EXECUTE")))
                .andExpect(jsonPath("$.items[0].policy_details.policySource", is("ACTION_TYPE_AUTO_EXECUTE")))
                .andExpect(jsonPath("$.items[0].planning_details.preparationPriorityScore", is(68)));

        mockMvc.perform(get("/api/shops/{shopId}/action-plans/{actionPlanId}", shopId, autoPlan.getId())
                        .header("Authorization", "Bearer " + jwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.execution_mode", is("AUTO_EXECUTABLE")))
                .andExpect(jsonPath("$.execution_details.automationReason", is("Allowed by global auto-execute policy for low risk action")))
                .andExpect(jsonPath("$.execution_details.policySource", is("ACTION_TYPE_AUTO_EXECUTE")))
                .andExpect(jsonPath("$.policy_details.policySource", is("ACTION_TYPE_AUTO_EXECUTE")))
                .andExpect(jsonPath("$.planning_details.preparationPriorityScore", is(68)));
    }

    @Test
    void approveCreateSellerTagAction_persistsExecutionAudit() throws Exception {
        when(safeWriteActionService.validateAndNormalize(eq(ActionType.CREATE_SELLER_TAG), any()))
                .thenReturn(Map.of("tagName", "Restock", "tagColor", "DEF1DD"));
        when(safeWriteActionService.executeApprovedWriteAction(any()))
                .thenReturn(Map.of(
                        "operation", "CREATE_SELLER_TAG",
                        "writeApplied", true,
                        "responseSummary", Map.of("resolvedTagId", 91)
                ));

        String createdJson = mockMvc.perform(post("/api/shops/{shopId}/action-plans", shopId)
                        .header("Authorization", "Bearer " + jwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ActionPlanCreateRequest(
                                ActionType.CREATE_SELLER_TAG,
                                null,
                                Map.of("tagName", "Restock", "tagColor", "DEF1DD")
                        ))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.action_type", is("CREATE_SELLER_TAG")))
                .andReturn()
                .getResponse()
                .getContentAsString();

        Long actionPlanId = objectMapper.readTree(createdJson).get("id").asLong();

        mockMvc.perform(patch("/api/shops/{shopId}/action-plans/{actionPlanId}/approve", shopId, actionPlanId)
                        .header("Authorization", "Bearer " + jwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("EXECUTED")))
                .andExpect(jsonPath("$.approved_by_user_id", is(ownerUserId.intValue())))
                .andExpect(jsonPath("$.execution_details.operation", is("CREATE_SELLER_TAG")))
                .andExpect(jsonPath("$.execution_details.responseSummary.resolvedTagId", is(91)));
    }

    @Test
    void approveUpdateSellerTagAction_persistsBeforeAfterAudit() throws Exception {
        when(safeWriteActionService.validateAndNormalize(eq(ActionType.UPDATE_SELLER_TAG), any()))
                .thenReturn(Map.of("tagId", 91L, "tagName", "Restock Updated", "tagColor", "E4EAFF", "expectedCurrentName", "Restock"));
        when(safeWriteActionService.executeApprovedWriteAction(any()))
                .thenReturn(Map.of(
                        "operation", "UPDATE_SELLER_TAG",
                        "writeApplied", true,
                        "responseSummary", Map.of(
                                "updatedTagId", 91,
                                "beforeTagName", "Restock",
                                "afterTagName", "Restock Updated",
                                "beforeTagColor", "DEF1DD",
                                "afterTagColor", "E4EAFF"
                        )
                ));

        String createdJson = mockMvc.perform(post("/api/shops/{shopId}/action-plans", shopId)
                        .header("Authorization", "Bearer " + jwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ActionPlanCreateRequest(
                                ActionType.UPDATE_SELLER_TAG,
                                null,
                                Map.of("tagId", 91, "tagName", "Restock Updated", "tagColor", "E4EAFF", "expectedCurrentName", "Restock")
                        ))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.action_type", is("UPDATE_SELLER_TAG")))
                .andExpect(jsonPath("$.execution_mode", is("APPROVAL_REQUIRED")))
                .andReturn()
                .getResponse()
                .getContentAsString();

        Long actionPlanId = objectMapper.readTree(createdJson).get("id").asLong();

        mockMvc.perform(patch("/api/shops/{shopId}/action-plans/{actionPlanId}/approve", shopId, actionPlanId)
                        .header("Authorization", "Bearer " + jwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("EXECUTED")))
                .andExpect(jsonPath("$.execution_details.operation", is("UPDATE_SELLER_TAG")))
                .andExpect(jsonPath("$.execution_details.responseSummary.updatedTagId", is(91)))
                .andExpect(jsonPath("$.execution_details.responseSummary.beforeTagName", is("Restock")))
                .andExpect(jsonPath("$.execution_details.responseSummary.afterTagName", is("Restock Updated")));
    }

    @Test
    void approveAssignSellerTagToCardAction_persistsBeforeAfterAudit() throws Exception {
        when(safeWriteActionService.validateAndNormalize(eq(ActionType.ASSIGN_SELLER_TAG_TO_CARD), any()))
                .thenReturn(Map.of(
                        "cardId", card.getId(),
                        "nmId", card.getNmId(),
                        "tagId", 91L,
                        "tagName", "Restock",
                        "expectedCurrentTagIds", List.of(12L)
                ));
        when(safeWriteActionService.executeApprovedWriteAction(any()))
                .thenReturn(Map.of(
                        "operation", "ASSIGN_SELLER_TAG_TO_CARD",
                        "writeApplied", true,
                        "responseSummary", Map.of(
                                "cardId", card.getId(),
                                "nmId", card.getNmId(),
                                "assignedTagId", 91,
                                "beforeTagIds", List.of(12),
                                "afterTagIds", List.of(12, 91)
                        )
                ));

        String createdJson = mockMvc.perform(post("/api/shops/{shopId}/action-plans", shopId)
                        .header("Authorization", "Bearer " + jwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ActionPlanCreateRequest(
                                ActionType.ASSIGN_SELLER_TAG_TO_CARD,
                                card.getId(),
                                Map.of("tagId", 91, "tagName", "Restock", "expectedCurrentTagIds", List.of(12))
                        ))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.action_type", is("ASSIGN_SELLER_TAG_TO_CARD")))
                .andExpect(jsonPath("$.execution_mode", is("APPROVAL_REQUIRED")))
                .andReturn()
                .getResponse()
                .getContentAsString();

        Long actionPlanId = objectMapper.readTree(createdJson).get("id").asLong();

        mockMvc.perform(patch("/api/shops/{shopId}/action-plans/{actionPlanId}/approve", shopId, actionPlanId)
                        .header("Authorization", "Bearer " + jwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("EXECUTED")))
                .andExpect(jsonPath("$.execution_details.operation", is("ASSIGN_SELLER_TAG_TO_CARD")))
                .andExpect(jsonPath("$.execution_details.responseSummary.assignedTagId", is(91)))
                .andExpect(jsonPath("$.execution_details.responseSummary.beforeTagIds[0]", is(12)))
                .andExpect(jsonPath("$.execution_details.responseSummary.afterTagIds[1]", is(91)));
    }

    @Test
    void approveUpdateCardDescriptionAction_persistsBeforeAfterAudit() throws Exception {
        when(safeWriteActionService.validateAndNormalize(eq(ActionType.UPDATE_CARD_DESCRIPTION), any()))
                .thenReturn(Map.of(
                        "cardId", card.getId(),
                        "nmId", card.getNmId(),
                        "newDescription", "Original product description with better proof.",
                        "expectedCurrentDescriptionHash", "abc"
                ));
        when(safeWriteActionService.executeApprovedWriteAction(any()))
                .thenReturn(Map.of(
                        "operation", "UPDATE_CARD_DESCRIPTION",
                        "writeApplied", true,
                        "responseSummary", Map.of(
                                "cardId", card.getId(),
                                "nmId", card.getNmId(),
                                "beforeDescriptionHash", "before",
                                "afterDescriptionHash", "after",
                                "beforeDescriptionLength", 29,
                                "afterDescriptionLength", 47
                        )
                ));

        String createdJson = mockMvc.perform(post("/api/shops/{shopId}/action-plans", shopId)
                        .header("Authorization", "Bearer " + jwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ActionPlanCreateRequest(
                                ActionType.UPDATE_CARD_DESCRIPTION,
                                card.getId(),
                                Map.of("newDescription", "Original product description with better proof.")
                        ))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.action_type", is("UPDATE_CARD_DESCRIPTION")))
                .andExpect(jsonPath("$.execution_mode", is("APPROVAL_REQUIRED")))
                .andExpect(jsonPath("$.risk_level", is("MEDIUM")))
                .andReturn()
                .getResponse()
                .getContentAsString();

        Long actionPlanId = objectMapper.readTree(createdJson).get("id").asLong();

        mockMvc.perform(patch("/api/shops/{shopId}/action-plans/{actionPlanId}/approve", shopId, actionPlanId)
                        .header("Authorization", "Bearer " + jwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("EXECUTED")))
                .andExpect(jsonPath("$.execution_details.operation", is("UPDATE_CARD_DESCRIPTION")))
                .andExpect(jsonPath("$.execution_details.responseSummary.cardId", is(card.getId().intValue())))
                .andExpect(jsonPath("$.execution_details.responseSummary.beforeDescriptionHash", is("before")))
                .andExpect(jsonPath("$.execution_details.responseSummary.afterDescriptionHash", is("after")));
    }
}
