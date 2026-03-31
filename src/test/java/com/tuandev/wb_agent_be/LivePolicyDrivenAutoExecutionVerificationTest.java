package com.tuandev.wb_agent_be;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tuandev.wb_agent_be.domain.dto.admin.AdminControlPlaneUpdateRequest;
import com.tuandev.wb_agent_be.domain.dto.shop.ShopRequest;
import com.tuandev.wb_agent_be.domain.entity.ActionExecutionMode;
import com.tuandev.wb_agent_be.domain.entity.ActionPlanIntent;
import com.tuandev.wb_agent_be.domain.entity.ActionOutcomeEvaluationResult;
import com.tuandev.wb_agent_be.domain.entity.ActionPlanRiskLevel;
import com.tuandev.wb_agent_be.domain.entity.ActionTargetType;
import com.tuandev.wb_agent_be.domain.entity.ActionType;
import com.tuandev.wb_agent_be.domain.entity.AiAnalysisIntent;
import com.tuandev.wb_agent_be.domain.entity.AiAnalysisStatus;
import com.tuandev.wb_agent_be.domain.entity.AiRiskLevel;
import com.tuandev.wb_agent_be.domain.entity.RecommendationPriority;
import com.tuandev.wb_agent_be.domain.entity.RecommendationStatus;
import com.tuandev.wb_agent_be.domain.entity.ShopStatus;
import com.tuandev.wb_agent_be.domain.entity.UserRole;
import com.tuandev.wb_agent_be.domain.entity.UserStatus;
import com.tuandev.wb_agent_be.domain.entity.WbAiAnalysisRequestEntity;
import com.tuandev.wb_agent_be.domain.entity.WbAiRecommendationEntity;
import com.tuandev.wb_agent_be.domain.entity.WbActionOutcomeEntity;
import com.tuandev.wb_agent_be.domain.entity.WbActionPlanEntity;
import com.tuandev.wb_agent_be.domain.entity.WbRecommendationEntity;
import com.tuandev.wb_agent_be.domain.entity.WbUserEntity;
import com.tuandev.wb_agent_be.domain.repository.WbAiAnalysisRequestRepository;
import com.tuandev.wb_agent_be.domain.repository.WbAiRecommendationRepository;
import com.tuandev.wb_agent_be.domain.repository.WbActionOutcomeRepository;
import com.tuandev.wb_agent_be.domain.repository.WbActionPlanRepository;
import com.tuandev.wb_agent_be.domain.repository.WbRecommendationRepository;
import com.tuandev.wb_agent_be.domain.repository.WbUserRepository;
import com.tuandev.wb_agent_be.security.JwtUtils;
import com.tuandev.wb_agent_be.service.ActionPlanService;
import com.tuandev.wb_agent_be.service.ShopService;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.core.task.SyncTaskExecutor;
import org.springframework.core.task.TaskExecutor;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import java.time.OffsetDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:postgresql://localhost:5432/wb_agent?currentSchema=live_policy_auto_execution_verification",
        "spring.datasource.username=wb_user",
        "spring.datasource.password=wb_password",
        "spring.datasource.driver-class-name=org.postgresql.Driver",
        "spring.jpa.hibernate.ddl-auto=none",
        "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.PostgreSQLDialect",
        "spring.jpa.properties.hibernate.default_schema=live_policy_auto_execution_verification",
        "spring.flyway.enabled=true",
        "spring.flyway.default-schema=live_policy_auto_execution_verification",
        "spring.flyway.schemas=live_policy_auto_execution_verification",
        "spring.flyway.create-schemas=true",
        "spring.main.allow-bean-definition-overriding=true",
        "sync.lock-prefix=live-policy-auto",
        "sync.scheduler.initial-delay=24h",
        "sync.cards.default-limit=10",
        "sync.cards.default-one-page=true",
        "sync.cards.stale-after=24h",
        "sync.stocks.default-size-limit=5",
        "sync.stocks.default-warehouse-limit=1",
        "sync.stocks.stale-after=24h",
        "sync.analytics.default-limit=5",
        "sync.analytics.default-period-days=30",
        "sync.analytics.default-one-page=true",
        "sync.analytics.stale-after=24h",
        "monitoring.scheduler.initial-delay=24h",
        "monitoring.scheduler.fixed-delay=24h",
        "monitoring.cooldown=30m",
        "monitoring.duplicate-action-window=30m",
        "wb.api.base-url=https://content-api.wildberries.ru",
        "wb.api.marketplace-base-url=https://marketplace-api.wildberries.ru",
        "wb.api.analytics-base-url=https://seller-analytics-api.wildberries.ru",
        "wb.api.timeout=30s"
})
class LivePolicyDrivenAutoExecutionVerificationTest {

    private static final Logger log = LoggerFactory.getLogger(LivePolicyDrivenAutoExecutionVerificationTest.class);
    @TestConfiguration
    static class LivePolicyAutoExecutionConfig {
        @Bean(name = "shopSyncTaskExecutor")
        TaskExecutor shopSyncTaskExecutor() {
            return new SyncTaskExecutor();
        }

        @Bean(name = "monitoringTaskExecutor")
        TaskExecutor monitoringTaskExecutor() {
            return new SyncTaskExecutor();
        }
    }

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private JwtUtils jwtUtils;
    @Autowired
    private WbUserRepository userRepository;
    @Autowired
    private ShopService shopService;
    @Autowired
    private WbActionPlanRepository actionPlanRepository;
    @Autowired
    private WbActionOutcomeRepository actionOutcomeRepository;
    @Autowired
    private WbAiAnalysisRequestRepository aiAnalysisRequestRepository;
    @Autowired
    private WbAiRecommendationRepository aiRecommendationRepository;
    @Autowired
    private WbRecommendationRepository recommendationRepository;
    @Autowired
    private ActionPlanService actionPlanService;
    @Autowired
    private ReactiveStringRedisTemplate redisTemplate;

    @Test
    void verifyPolicyDrivenAutoExecutionAgainstRealRuntime() throws Exception {
        String wbToken = liveWbToken();
        Assumptions.assumeTrue(wbToken != null && !wbToken.isBlank(), "WB live token is required");

        Long shopId = null;
        try {
            WbUserEntity admin = userRepository.save(WbUserEntity.builder()
                    .email("live-policy-admin-" + UUID.randomUUID() + "@test.com")
                    .passwordHash("hash")
                    .role(UserRole.ROLE_ADMIN)
                    .status(UserStatus.ACTIVE)
                    .build());
            WbUserEntity seller = userRepository.save(WbUserEntity.builder()
                    .email("live-policy-seller-" + UUID.randomUUID() + "@test.com")
                    .passwordHash("hash")
                    .role(UserRole.ROLE_SELLER)
                    .status(UserStatus.ACTIVE)
                    .build());

            String adminJwt = jwtUtils.generateJwtToken(admin.getEmail(), admin.getUserId(), admin.getRole().name());
            String sellerJwt = jwtUtils.generateJwtToken(seller.getEmail(), seller.getUserId(), seller.getRole().name());

            mockMvc.perform(put("/api/admin/control-plane/policies/AUTO_EXECUTE_ACTIONS")
                            .header("Authorization", "Bearer " + adminJwt)
                            .contentType(APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(new AdminControlPlaneUpdateRequest(List.of("ACK_RECOMMENDATION"), true))))
                    .andExpect(status().isOk());
            mockMvc.perform(put("/api/admin/control-plane/policies/ALWAYS_REQUIRE_APPROVAL_ACTIONS")
                            .header("Authorization", "Bearer " + adminJwt)
                            .contentType(APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(new AdminControlPlaneUpdateRequest(
                                    List.of(
                                            "CREATE_SELLER_TAG",
                                            "DELETE_SELLER_TAG",
                                            "PREPARE_LISTING_UPDATE",
                                            "PREPARE_ADS_STRATEGY",
                                            "PREPARE_REPLY_DRAFT"
                                    ),
                                    true
                            ))))
                    .andExpect(status().isOk());

            ShopRequest shopRequest = new ShopRequest();
            shopRequest.setName("Live Policy Auto Shop " + UUID.randomUUID());
            shopRequest.setWbApiKey(wbToken);
            shopId = shopService.createShop(seller.getUserId(), shopRequest).getShopId();
            clearLocks(shopId);

            WbAiAnalysisRequestEntity analysisRequest = new WbAiAnalysisRequestEntity();
            analysisRequest.setShop(shopService.getShopOrThrow(shopId));
            analysisRequest.setIntent(AiAnalysisIntent.INVENTORY_HEALTH);
            analysisRequest.setWindowDays(30);
            analysisRequest.setItemLimit(5);
            analysisRequest.setFiltersJson(Map.of());
            analysisRequest.setContextJson(Map.of("source", "live-policy-auto"));
            analysisRequest.setStatus(AiAnalysisStatus.COMPLETED);
            analysisRequest.setRequestedAt(OffsetDateTime.now().minusMinutes(5));
            analysisRequest.setCompletedAt(OffsetDateTime.now().minusMinutes(4));
            analysisRequest.setUsedResearchSnippets(List.of());
            analysisRequest = aiAnalysisRequestRepository.save(analysisRequest);

            WbAiRecommendationEntity aiRecommendation = new WbAiRecommendationEntity();
            aiRecommendation.setShop(shopService.getShopOrThrow(shopId));
            aiRecommendation.setAnalysisRequest(analysisRequest);
            aiRecommendation.setSummary("Acknowledge a safe seller recommendation");
            aiRecommendation.setKeyFindings(List.of("Live verification recommendation"));
            aiRecommendation.setReasons(List.of("Policy-driven auto execution verification"));
            aiRecommendation.setSuggestedActions(List.of("ACK_RECOMMENDATION"));
            aiRecommendation.setRiskLevel(AiRiskLevel.LOW);
            aiRecommendation.setModelName("live-verification");
            aiRecommendation.setRawResponse(Map.of("source", "live-policy-auto"));
            aiRecommendation.setGeneratedAt(OffsetDateTime.now().minusMinutes(3));
            aiRecommendation = aiRecommendationRepository.save(aiRecommendation);

            WbRecommendationEntity recommendation = new WbRecommendationEntity();
            recommendation.setShop(shopService.getShopOrThrow(shopId));
            recommendation.setAnalysisRequest(analysisRequest);
            recommendation.setAiRecommendation(aiRecommendation);
            recommendation.setTitle("Live policy auto recommendation");
            recommendation.setSummary("Acknowledge the recommendation through system auto execution");
            recommendation.setReason("Policy-driven auto execution verification");
            recommendation.setSuggestedAction("ACK_RECOMMENDATION");
            recommendation.setIntent(AiAnalysisIntent.INVENTORY_HEALTH);
            recommendation.setPriority(RecommendationPriority.MEDIUM);
            recommendation.setRiskLevel(AiRiskLevel.LOW);
            recommendation.setStatus(RecommendationStatus.OPEN);
            recommendation.setDedupeKey("live-policy-auto-" + UUID.randomUUID());
            recommendation.setCreatedAt(OffsetDateTime.now().minusMinutes(2));
            recommendation.setUpdatedAt(OffsetDateTime.now().minusMinutes(2));
            recommendation = recommendationRepository.save(recommendation);

            WbActionPlanEntity autoAck = actionPlanService.createAndAutoExecuteSystemActionPlan(
                    shopService.getShopOrThrow(shopId),
                    ActionPlanIntent.RECOMMENDATION_MANAGEMENT,
                    ActionType.ACK_RECOMMENDATION,
                    ActionTargetType.RECOMMENDATION,
                    recommendation.getId(),
                    "Auto acknowledge recommendation",
                    "Automatically acknowledge a low-risk recommendation under approved policy.",
                    Map.of("recommendationId", recommendation.getId()),
                    ActionPlanRiskLevel.LOW
            );

            List<WbActionPlanEntity> ackPlans = actionPlanRepository.findByShop_ShopId(shopId).stream()
                    .filter(plan -> plan.getActionType() == ActionType.ACK_RECOMMENDATION)
                    .sorted(Comparator.comparing(WbActionPlanEntity::getCreatedAt).reversed())
                    .toList();

            assertEquals(1, ackPlans.size(), "Expected one policy-driven auto acknowledgement action");
            assertEquals(ActionExecutionMode.AUTO_EXECUTABLE, autoAck.getExecutionMode());
            assertEquals(com.tuandev.wb_agent_be.domain.entity.ActionPlanStatus.EXECUTED, autoAck.getStatus());
            assertNotNull(autoAck.getExecutedAt());
            assertEquals("Allowed by global auto-execute policy for low risk action", autoAck.getExecutionDetails().get("automationReason"));
            assertEquals("AUTO_EXECUTE_ACTIONS", autoAck.getExecutionDetails().get("policySource"));
            assertFalse(objectMapper.writeValueAsString(autoAck.getExecutionDetails()).contains(wbToken));

            WbActionOutcomeEntity outcome = actionOutcomeRepository.findByActionPlan_Id(autoAck.getId()).orElseThrow();
            assertNotNull(outcome.getBeforeMetrics());
            assertNotNull(outcome.getAfterMetrics());
            assertNotNull(outcome.getDeltaMetrics());
            assertEquals(ActionOutcomeEvaluationResult.SUCCESS, outcome.getEvaluationResult());

            String listJson = mockMvc.perform(get("/api/shops/{shopId}/action-plans", shopId)
                            .header("Authorization", "Bearer " + sellerJwt))
                    .andExpect(status().isOk())
                    .andReturn()
                    .getResponse()
                    .getContentAsString();
            JsonNode list = objectMapper.readTree(listJson);
            JsonNode matchingItem = findActionPlanNode(list.get("items"), autoAck.getId());
            assertNotNull(matchingItem);
            assertEquals("AUTO_EXECUTABLE", matchingItem.get("execution_mode").asText());
            assertEquals("AUTO_EXECUTE_ACTIONS", matchingItem.get("execution_details").get("policySource").asText());

            String detailJson = mockMvc.perform(get("/api/shops/{shopId}/action-plans/{actionPlanId}", shopId, autoAck.getId())
                            .header("Authorization", "Bearer " + sellerJwt))
                    .andExpect(status().isOk())
                    .andReturn()
                    .getResponse()
                    .getContentAsString();
            JsonNode detail = objectMapper.readTree(detailJson);
            assertEquals("AUTO_EXECUTABLE", detail.get("execution_mode").asText());
            assertEquals("Allowed by global auto-execute policy for low risk action", detail.get("execution_details").get("automationReason").asText());
            assertEquals("AUTO_EXECUTE_ACTIONS", detail.get("execution_details").get("policySource").asText());
            assertFalse(detailJson.contains(wbToken), "Seller-facing action detail must not leak WB token");

            String outcomesJson = mockMvc.perform(get("/api/shops/{shopId}/action-outcomes", shopId)
                            .header("Authorization", "Bearer " + sellerJwt)
                            .param("actionType", ActionType.ACK_RECOMMENDATION.name())
                            .param("page", "0")
                            .param("size", "10"))
                    .andExpect(status().isOk())
                    .andReturn()
                    .getResponse()
                    .getContentAsString();
            JsonNode outcomes = objectMapper.readTree(outcomesJson);
            assertTrue(outcomes.get("total_elements").asInt() >= 1);

            log.info("LIVE_POLICY_AUTO_EXECUTION_COMMAND set AUTO_EXECUTE_ACTIONS=[ACK_RECOMMENDATION], remove ACK_RECOMMENDATION from ALWAYS_REQUIRE_APPROVAL_ACTIONS, create system recommendation action, auto execute");
            log.info("LIVE_POLICY_AUTO_EXECUTION_DB_STATE shopId={} ackPlans={} recommendations={} outcomes={}",
                    shopId,
                    ackPlans.size(),
                    recommendationRepository.countByShop_ShopId(shopId),
                    actionOutcomeRepository.countByShop_ShopIdAndActionType(shopId, ActionType.ACK_RECOMMENDATION));
            log.info("LIVE_POLICY_AUTO_EXECUTION_EVIDENCE actionPlanId={} executionMode={} status={} policySource={} outcome={} sellerVisible=true",
                    autoAck.getId(),
                    autoAck.getExecutionMode(),
                    autoAck.getStatus(),
                    autoAck.getExecutionDetails().get("policySource"),
                    outcome.getEvaluationResult());
        } finally {
            clearLocks(shopId == null ? 1L : shopId);
        }
    }

    private JsonNode findActionPlanNode(JsonNode items, Long actionPlanId) {
        if (items == null || !items.isArray()) {
            return null;
        }
        for (JsonNode item : items) {
            if (item.path("id").asLong() == actionPlanId) {
                return item;
            }
        }
        return null;
    }

    private void clearLocks(Long shopId) {
        List<String> keys = List.of(
                "live-policy-auto:sync:cards:lock:" + shopId,
                "live-policy-auto:sync:stocks:lock:" + shopId,
                "live-policy-auto:sync:analytics:lock:" + shopId,
                "live-policy-auto:sync:monitoring:lock:" + shopId
        );
        keys.forEach(key -> redisTemplate.opsForValue().delete(key).block());
    }

    private String liveWbToken() {
        String value = System.getenv("WB_API_KEY");
        return value == null || value.isBlank() ? null : value;
    }
}
