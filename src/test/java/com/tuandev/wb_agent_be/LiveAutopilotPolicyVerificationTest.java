package com.tuandev.wb_agent_be;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tuandev.wb_agent_be.domain.entity.ActionPlanIntent;
import com.tuandev.wb_agent_be.domain.entity.ActionPlanRiskLevel;
import com.tuandev.wb_agent_be.domain.entity.ActionPlanSourceType;
import com.tuandev.wb_agent_be.domain.entity.ActionPlanStatus;
import com.tuandev.wb_agent_be.domain.entity.ActionTargetType;
import com.tuandev.wb_agent_be.domain.entity.ActionType;
import com.tuandev.wb_agent_be.domain.entity.AiAnalysisIntent;
import com.tuandev.wb_agent_be.domain.entity.AiAnalysisStatus;
import com.tuandev.wb_agent_be.domain.entity.AiRiskLevel;
import com.tuandev.wb_agent_be.domain.entity.ControlPlaneConfigKey;
import com.tuandev.wb_agent_be.domain.entity.RecommendationPriority;
import com.tuandev.wb_agent_be.domain.entity.RecommendationStatus;
import com.tuandev.wb_agent_be.domain.entity.ShopStatus;
import com.tuandev.wb_agent_be.domain.entity.UserRole;
import com.tuandev.wb_agent_be.domain.entity.UserStatus;
import com.tuandev.wb_agent_be.domain.entity.WbActionOutcomeEntity;
import com.tuandev.wb_agent_be.domain.entity.WbActionPlanEntity;
import com.tuandev.wb_agent_be.domain.entity.WbAiAnalysisRequestEntity;
import com.tuandev.wb_agent_be.domain.entity.WbAiRecommendationEntity;
import com.tuandev.wb_agent_be.domain.entity.WbRecommendationEntity;
import com.tuandev.wb_agent_be.domain.entity.WbShopEntity;
import com.tuandev.wb_agent_be.domain.entity.WbUserEntity;
import com.tuandev.wb_agent_be.domain.repository.WbActionOutcomeRepository;
import com.tuandev.wb_agent_be.domain.repository.WbActionPlanRepository;
import com.tuandev.wb_agent_be.domain.repository.WbAiAnalysisRequestRepository;
import com.tuandev.wb_agent_be.domain.repository.WbAiRecommendationRepository;
import com.tuandev.wb_agent_be.domain.repository.WbControlPlaneConfigRepository;
import com.tuandev.wb_agent_be.domain.repository.WbRecommendationRepository;
import com.tuandev.wb_agent_be.domain.repository.WbShopRepository;
import com.tuandev.wb_agent_be.domain.repository.WbUserRepository;
import com.tuandev.wb_agent_be.security.JwtUtils;
import com.tuandev.wb_agent_be.service.ActionPlanService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class LiveAutopilotPolicyVerificationTest {

    private static final Logger log = LoggerFactory.getLogger(LiveAutopilotPolicyVerificationTest.class);

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private JwtUtils jwtUtils;
    @Autowired
    private WbUserRepository userRepository;
    @Autowired
    private WbShopRepository shopRepository;
    @Autowired
    private WbControlPlaneConfigRepository configRepository;
    @Autowired
    private WbAiAnalysisRequestRepository analysisRequestRepository;
    @Autowired
    private WbAiRecommendationRepository aiRecommendationRepository;
    @Autowired
    private WbRecommendationRepository recommendationRepository;
    @Autowired
    private WbActionPlanRepository actionPlanRepository;
    @Autowired
    private WbActionOutcomeRepository actionOutcomeRepository;
    @Autowired
    private ActionPlanService actionPlanService;

    private String adminJwt;
    private String sellerJwt;
    private Long shopId;
    private Long recommendationId;
    private WbShopEntity shop;

    @BeforeEach
    void setUp() {
        actionOutcomeRepository.deleteAll();
        actionPlanRepository.deleteAll();
        recommendationRepository.deleteAll();
        aiRecommendationRepository.deleteAll();
        analysisRequestRepository.deleteAll();
        configRepository.deleteAll();
        shopRepository.deleteAll();
        userRepository.deleteAll();

        WbUserEntity admin = userRepository.save(WbUserEntity.builder()
                .email("autopilot-admin@test.com")
                .passwordHash("hash")
                .role(UserRole.ROLE_ADMIN)
                .status(UserStatus.ACTIVE)
                .build());
        WbUserEntity seller = userRepository.save(WbUserEntity.builder()
                .email("autopilot-seller@test.com")
                .passwordHash("hash")
                .role(UserRole.ROLE_SELLER)
                .status(UserStatus.ACTIVE)
                .build());
        adminJwt = jwtUtils.generateJwtToken(admin.getEmail(), admin.getUserId(), admin.getRole().name());
        sellerJwt = jwtUtils.generateJwtToken(seller.getEmail(), seller.getUserId(), seller.getRole().name());

        shop = shopRepository.save(WbShopEntity.builder()
                .user(seller)
                .name("Autopilot Policy Shop")
                .status(ShopStatus.ACTIVE)
                .build());
        shopId = shop.getShopId();

        WbAiAnalysisRequestEntity analysisRequest = analysisRequestRepository.save(seedAnalysis(shop));
        WbAiRecommendationEntity aiRecommendation = aiRecommendationRepository.save(seedAiRecommendation(shop, analysisRequest));
        recommendationId = recommendationRepository.save(seedRecommendation(shop, analysisRequest, aiRecommendation)).getId();
    }

    @Test
    void adminPolicyShapesAutopilotTierWhileBackendCeilingStillDominates() throws Exception {
        updatePolicy(ControlPlaneConfigKey.FEATURE_AUTOPILOT_POLICY, true);
        updatePolicy(ControlPlaneConfigKey.AUTOPILOT_AUTO_EXECUTE_ACTIONS, List.of("ACK_RECOMMENDATION"));
        updatePolicy(ControlPlaneConfigKey.AUTOPILOT_APPROVAL_REQUIRED_ACTIONS, List.of());

        WbActionPlanEntity autoPlan = actionPlanService.createAndAutoExecuteSystemActionPlan(
                shop,
                ActionPlanIntent.RECOMMENDATION_MANAGEMENT,
                ActionType.ACK_RECOMMENDATION,
                ActionTargetType.RECOMMENDATION,
                recommendationId,
                "Acknowledge recommendation automatically",
                "Autopilot is allowed to clear low-risk queue pressure.",
                Map.of("recommendationId", recommendationId),
                ActionPlanRiskLevel.LOW
        );

        assertEquals(ActionPlanSourceType.SYSTEM, autoPlan.getSourceType());
        assertEquals(ActionPlanStatus.EXECUTED, autoPlan.getStatus());
        assertEquals("AUTO_EXECUTE", autoPlan.getPolicyDetails().get("autopilotTier"));
        assertEquals("ACTION_TYPE_AUTO_EXECUTE", autoPlan.getPolicyDetails().get("policySource"));

        WbActionOutcomeEntity outcome = actionOutcomeRepository.findByActionPlan_Id(autoPlan.getId()).orElseThrow();
        assertNotNull(outcome.getBeforeMetrics());
        assertNotNull(outcome.getAfterMetrics());

        String sellerActionJson = mockMvc.perform(get("/api/shops/{shopId}/action-plans/{actionPlanId}", shopId, autoPlan.getId())
                        .header("Authorization", "Bearer " + sellerJwt))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        JsonNode sellerAction = objectMapper.readTree(sellerActionJson);
        assertEquals("AUTO_EXECUTABLE", sellerAction.get("execution_mode").asText());
        assertEquals("ACTION_TYPE_AUTO_EXECUTE", sellerAction.get("policy_details").get("policySource").asText());
        assertEquals("ACTION_TYPE_AUTO_EXECUTE", sellerAction.get("execution_details").get("policySource").asText());

        updatePolicy(ControlPlaneConfigKey.AUTOPILOT_AUTO_EXECUTE_ACTIONS, List.of("ACK_RECOMMENDATION", "UPDATE_SELLER_TAG"));
        String createdJson = mockMvc.perform(post("/api/shops/{shopId}/action-plans", shopId)
                        .header("Authorization", "Bearer " + sellerJwt)
                        .contentType(APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "actionType", "UPDATE_SELLER_TAG",
                                "proposedPayload", Map.of(
                                        "tagId", 91,
                                        "tagName", "Autopilot Tag",
                                        "tagColor", "E4EAFF"
                                )
                        ))))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();
        JsonNode created = objectMapper.readTree(createdJson);
        assertEquals("APPROVAL_REQUIRED", created.get("execution_mode").asText());
        assertEquals("BACKEND_AUTO_EXECUTION_CEILING", created.get("policy_details").get("policySource").asText());

        log.info("LIVE_AUTOPILOT_POLICY_EVIDENCE shopId={} autoPlanId={} autoTier={} createdMode={} ceilingSource={} outcomes={}",
                shopId,
                autoPlan.getId(),
                autoPlan.getPolicyDetails().get("autopilotTier"),
                created.get("execution_mode").asText(),
                created.get("policy_details").get("policySource").asText(),
                actionOutcomeRepository.count());
        assertTrue(sellerActionJson != null && !sellerActionJson.contains("wbApiKey"));
    }

    private void updatePolicy(ControlPlaneConfigKey key, Object value) throws Exception {
        mockMvc.perform(put(policyPath(key), key)
                        .header("Authorization", "Bearer " + adminJwt)
                        .contentType(APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("value", value, "enabled", true))))
                .andExpect(status().isOk());
    }

    private String policyPath(ControlPlaneConfigKey key) {
        return key.group().name().equals("FEATURE_FLAG")
                ? "/api/admin/control-plane/feature-flags/{key}"
                : "/api/admin/control-plane/policies/{key}";
    }

    private WbAiAnalysisRequestEntity seedAnalysis(WbShopEntity shop) {
        WbAiAnalysisRequestEntity analysis = new WbAiAnalysisRequestEntity();
        analysis.setShop(shop);
        analysis.setIntent(AiAnalysisIntent.INVENTORY_HEALTH);
        analysis.setStatus(AiAnalysisStatus.COMPLETED);
        analysis.setContextJson(Map.of("products", List.of()));
        analysis.setRequestedAt(OffsetDateTime.parse("2026-03-31T01:00:00Z"));
        analysis.setCompletedAt(OffsetDateTime.parse("2026-03-31T01:01:00Z"));
        return analysis;
    }

    private WbAiRecommendationEntity seedAiRecommendation(WbShopEntity shop, WbAiAnalysisRequestEntity analysis) {
        WbAiRecommendationEntity recommendation = new WbAiRecommendationEntity();
        recommendation.setShop(shop);
        recommendation.setAnalysisRequest(analysis);
        recommendation.setModelName("gemini-mock");
        recommendation.setSummary("Acknowledge low-risk recommendation");
        recommendation.setKeyFindings(List.of("One low-risk queue item"));
        recommendation.setReasons(List.of("Queue can be cleared safely"));
        recommendation.setSuggestedActions(List.of("Acknowledge"));
        recommendation.setRiskLevel(AiRiskLevel.LOW);
        recommendation.setRawResponse(Map.of("summary", "Acknowledge low-risk recommendation"));
        recommendation.setGeneratedAt(OffsetDateTime.parse("2026-03-31T01:02:00Z"));
        return recommendation;
    }

    private WbRecommendationEntity seedRecommendation(WbShopEntity shop,
                                                      WbAiAnalysisRequestEntity analysis,
                                                      WbAiRecommendationEntity aiRecommendation) {
        WbRecommendationEntity recommendation = new WbRecommendationEntity();
        recommendation.setShop(shop);
        recommendation.setAnalysisRequest(analysis);
        recommendation.setAiRecommendation(aiRecommendation);
        recommendation.setIntent(AiAnalysisIntent.INVENTORY_HEALTH);
        recommendation.setPriority(RecommendationPriority.MEDIUM);
        recommendation.setRiskLevel(AiRiskLevel.LOW);
        recommendation.setStatus(RecommendationStatus.OPEN);
        recommendation.setTitle("Low-risk recommendation");
        recommendation.setSummary("Safe to acknowledge");
        recommendation.setReason("Live autopilot policy verification");
        recommendation.setSuggestedAction("Acknowledge");
        recommendation.setDedupeKey("live-autopilot-policy");
        recommendation.setCreatedAt(OffsetDateTime.parse("2026-03-31T01:02:00Z"));
        recommendation.setUpdatedAt(OffsetDateTime.parse("2026-03-31T01:02:00Z"));
        return recommendation;
    }
}
