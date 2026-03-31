package com.tuandev.wb_agent_be;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tuandev.wb_agent_be.domain.dto.action.ActionPlanCreateRequest;
import com.tuandev.wb_agent_be.domain.dto.shop.ShopRequest;
import com.tuandev.wb_agent_be.domain.entity.ActionOutcomeEvaluationResult;
import com.tuandev.wb_agent_be.domain.entity.ActionPlanStatus;
import com.tuandev.wb_agent_be.domain.entity.ActionType;
import com.tuandev.wb_agent_be.domain.entity.AiAnalysisIntent;
import com.tuandev.wb_agent_be.domain.entity.AiAnalysisStatus;
import com.tuandev.wb_agent_be.domain.entity.AiRiskLevel;
import com.tuandev.wb_agent_be.domain.entity.RecommendationPriority;
import com.tuandev.wb_agent_be.domain.entity.RecommendationStatus;
import com.tuandev.wb_agent_be.domain.entity.UserRole;
import com.tuandev.wb_agent_be.domain.entity.UserStatus;
import com.tuandev.wb_agent_be.domain.entity.WbActionOutcomeEntity;
import com.tuandev.wb_agent_be.domain.entity.WbAiAnalysisRequestEntity;
import com.tuandev.wb_agent_be.domain.entity.WbAiRecommendationEntity;
import com.tuandev.wb_agent_be.domain.entity.WbRecommendationEntity;
import com.tuandev.wb_agent_be.domain.entity.WbUserEntity;
import com.tuandev.wb_agent_be.domain.repository.WbActionOutcomeRepository;
import com.tuandev.wb_agent_be.domain.repository.WbActionPlanRepository;
import com.tuandev.wb_agent_be.domain.repository.WbAiAnalysisRequestRepository;
import com.tuandev.wb_agent_be.domain.repository.WbAiRecommendationRepository;
import com.tuandev.wb_agent_be.domain.repository.WbRecommendationRepository;
import com.tuandev.wb_agent_be.domain.repository.WbUserRepository;
import com.tuandev.wb_agent_be.security.JwtUtils;
import com.tuandev.wb_agent_be.service.ShopService;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.core.task.SyncTaskExecutor;
import org.springframework.core.task.TaskExecutor;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import javax.sql.DataSource;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:postgresql://localhost:5432/wb_agent?currentSchema=live_action_outcome_verification",
        "spring.datasource.username=wb_user",
        "spring.datasource.password=wb_password",
        "spring.datasource.driver-class-name=org.postgresql.Driver",
        "spring.jpa.hibernate.ddl-auto=none",
        "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.PostgreSQLDialect",
        "spring.jpa.properties.hibernate.default_schema=live_action_outcome_verification",
        "spring.flyway.enabled=true",
        "spring.flyway.default-schema=live_action_outcome_verification",
        "spring.flyway.schemas=live_action_outcome_verification",
        "spring.flyway.create-schemas=true",
        "spring.main.allow-bean-definition-overriding=true",
        "sync.lock-prefix=live-action-outcome",
        "sync.scheduler.initial-delay=24h",
        "monitoring.scheduler.initial-delay=24h",
        "monitoring.scheduler.fixed-delay=24h",
        "sync.cards.default-limit=10",
        "sync.cards.default-one-page=true",
        "sync.cards.stale-after=1s",
        "sync.stocks.default-size-limit=5",
        "sync.stocks.default-warehouse-limit=1",
        "sync.stocks.stale-after=1s",
        "sync.analytics.default-limit=5",
        "sync.analytics.default-period-days=30",
        "sync.analytics.default-one-page=true",
        "sync.analytics.stale-after=1s",
        "wb.api.base-url=https://content-api.wildberries.ru",
        "wb.api.marketplace-base-url=https://marketplace-api.wildberries.ru",
        "wb.api.analytics-base-url=https://seller-analytics-api.wildberries.ru",
        "wb.api.timeout=30s"
})
class LiveActionOutcomeVerificationTest {

    private static final Logger log = LoggerFactory.getLogger(LiveActionOutcomeVerificationTest.class);
    private static final String LIVE_SCHEMA = "live_action_outcome_verification";

    @TestConfiguration
    static class LiveActionOutcomeConfig {
        @Bean(name = "shopSyncTaskExecutor")
        TaskExecutor shopSyncTaskExecutor() {
            return new SyncTaskExecutor();
        }
    }

    @Autowired
    private DataSource dataSource;
    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private JwtUtils jwtUtils;
    @Autowired
    private WbUserRepository userRepository;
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
    private ShopService shopService;
    @Autowired
    private ReactiveStringRedisTemplate redisTemplate;

    @Test
    void verifyActionOutcomesAgainstRealShopData() throws Exception {
        String wbToken = liveWbToken();
        Assumptions.assumeTrue(wbToken != null && !wbToken.isBlank(), "WB live token is required");

        Flyway flyway = Flyway.configure()
                .dataSource(dataSource)
                .defaultSchema(LIVE_SCHEMA)
                .schemas(LIVE_SCHEMA)
                .createSchemas(true)
                .cleanDisabled(false)
                .load();
        flyway.clean();
        flyway.migrate();
        clearShopSyncLocks(1L);

        WbUserEntity user = userRepository.save(WbUserEntity.builder()
                .email("live-action-outcome-" + UUID.randomUUID() + "@test.com")
                .passwordHash("hash")
                .role(UserRole.ROLE_SELLER)
                .status(UserStatus.ACTIVE)
                .build());

        Long shopId = null;
        try {
            ShopRequest shopRequest = new ShopRequest();
            shopRequest.setName("Live Action Outcome Shop " + UUID.randomUUID());
            shopRequest.setWbApiKey(wbToken);
            shopId = shopService.createShop(user.getUserId(), shopRequest).getShopId();
            clearShopSyncLocks(shopId);

            String jwt = jwtUtils.generateJwtToken(user.getEmail(), user.getUserId(), user.getRole().name());

            WbAiAnalysisRequestEntity analysisRequest = new WbAiAnalysisRequestEntity();
            analysisRequest.setShop(shopService.getShopOrThrow(shopId));
            analysisRequest.setIntent(AiAnalysisIntent.INVENTORY_HEALTH);
            analysisRequest.setStatus(AiAnalysisStatus.COMPLETED);
            analysisRequest.setContextJson(Map.of("products", List.of()));
            analysisRequest.setRequestedAt(OffsetDateTime.parse("2026-03-30T04:00:00Z"));
            analysisRequest.setCompletedAt(OffsetDateTime.parse("2026-03-30T04:01:00Z"));
            analysisRequest = analysisRequestRepository.save(analysisRequest);

            WbAiRecommendationEntity aiRecommendation = new WbAiRecommendationEntity();
            aiRecommendation.setAnalysisRequest(analysisRequest);
            aiRecommendation.setShop(shopService.getShopOrThrow(shopId));
            aiRecommendation.setModelName("manual-live-proof");
            aiRecommendation.setSummary("Summary");
            aiRecommendation.setKeyFindings(List.of("Finding"));
            aiRecommendation.setReasons(List.of("Reason"));
            aiRecommendation.setSuggestedActions(List.of("Acknowledge"));
            aiRecommendation.setRiskLevel(AiRiskLevel.LOW);
            aiRecommendation.setRawResponse(Map.of("summary", "Summary"));
            aiRecommendation.setGeneratedAt(OffsetDateTime.parse("2026-03-30T04:01:00Z"));
            aiRecommendation = aiRecommendationRepository.save(aiRecommendation);

            WbRecommendationEntity recommendation = new WbRecommendationEntity();
            recommendation.setShop(shopService.getShopOrThrow(shopId));
            recommendation.setAnalysisRequest(analysisRequest);
            recommendation.setAiRecommendation(aiRecommendation);
            recommendation.setIntent(AiAnalysisIntent.INVENTORY_HEALTH);
            recommendation.setPriority(RecommendationPriority.HIGH);
            recommendation.setRiskLevel(AiRiskLevel.LOW);
            recommendation.setStatus(RecommendationStatus.OPEN);
            recommendation.setTitle("Live open recommendation");
            recommendation.setSummary("Summary");
            recommendation.setReason("Reason");
            recommendation.setSuggestedAction("Action");
            recommendation.setDedupeKey("live-dedupe");
            recommendation.setCreatedAt(OffsetDateTime.parse("2026-03-30T04:02:00Z"));
            recommendation.setUpdatedAt(OffsetDateTime.parse("2026-03-30T04:02:00Z"));
            recommendation = recommendationRepository.save(recommendation);

            Long ackActionPlanId = createActionPlan(jwt, shopId, new ActionPlanCreateRequest(
                    ActionType.ACK_RECOMMENDATION,
                    recommendation.getId(),
                    Map.of()
            ));
            JsonNode approvedAck = approveActionPlan(jwt, shopId, ackActionPlanId);
            assertEquals("EXECUTED", approvedAck.get("status").asText());

            String outcomeResponseBody = mockMvc.perform(get("/api/shops/{shopId}/action-outcomes", shopId)
                            .header("Authorization", "Bearer " + jwt))
                    .andExpect(status().isOk())
                    .andReturn()
                    .getResponse()
                    .getContentAsString();
            JsonNode outcomes = objectMapper.readTree(outcomeResponseBody);

            assertEquals(1, outcomes.get("total_elements").asInt());
            assertFalse(outcomeResponseBody.contains(wbToken), "Outcome API must never leak the WB token");
            assertFalse(outcomeResponseBody.toLowerCase().contains("gemini"), "Outcome API must not leak Gemini credentials");

            List<WbActionOutcomeEntity> persistedOutcomes = actionOutcomeRepository.findByShop_ShopId(shopId);
            assertEquals(persistedOutcomes.size(), actionOutcomeRepository.countByShop_ShopId(shopId));
            assertEquals(1, persistedOutcomes.size());
            assertEquals(persistedOutcomes.size(),
                    persistedOutcomes.stream().map(outcome -> outcome.getActionPlan().getId()).distinct().count(),
                    "Outcome rows must stay one-per-action-plan");
            WbActionOutcomeEntity ackOutcome = persistedOutcomes.getFirst();
            assertEquals(ActionType.ACK_RECOMMENDATION, ackOutcome.getActionType());
            assertEquals(ActionOutcomeEvaluationResult.SUCCESS, ackOutcome.getEvaluationResult());
            assertNotNull(ackOutcome.getBeforeMetrics());
            assertFalse(ackOutcome.getBeforeMetrics().isEmpty());
            assertNotNull(ackOutcome.getAfterMetrics());
            assertFalse(ackOutcome.getAfterMetrics().isEmpty());
            assertNotNull(ackOutcome.getDeltaMetrics());
            assertFalse(ackOutcome.getDeltaMetrics().isEmpty());
            assertNotNull(ackOutcome.getMeasuredFrom());
            assertNotNull(ackOutcome.getMeasuredTo());
            assertNotNull(ackOutcome.getEvaluatedAt());
            assertNull(ackOutcome.getNmId());
            @SuppressWarnings("unchecked")
            Map<String, Object> beforeRecommendations = (Map<String, Object>) ackOutcome.getBeforeMetrics().get("recommendations");
            @SuppressWarnings("unchecked")
            Map<String, Object> afterRecommendations = (Map<String, Object>) ackOutcome.getAfterMetrics().get("recommendations");
            assertEquals("OPEN",
                    beforeRecommendations.get("targetStatus"));
            assertEquals("ACKNOWLEDGED",
                    afterRecommendations.get("targetStatus"));
            assertEquals("OPEN", ackOutcome.getDeltaMetrics().get("beforeRecommendationStatus"));
            assertEquals("ACKNOWLEDGED", ackOutcome.getDeltaMetrics().get("afterRecommendationStatus"));
            assertFalse(objectMapper.writeValueAsString(ackOutcome.getBeforeMetrics()).contains(wbToken));
            assertFalse(objectMapper.writeValueAsString(ackOutcome.getAfterMetrics()).contains(wbToken));
            assertFalse(objectMapper.writeValueAsString(ackOutcome.getDeltaMetrics()).contains(wbToken));

            log.info("LIVE_ACTION_OUTCOME_REQUEST_SCOPE shopId={} actions=[ACK_RECOMMENDATION]",
                    shopId);
            log.info("LIVE_ACTION_OUTCOME_DB_STATE analyses={} aiRecommendations={} recommendations={} actionPlans={} outcomes={}",
                    analysisRequestRepository.count(),
                    aiRecommendationRepository.count(),
                    recommendationRepository.countByShop_ShopId(shopId),
                    actionPlanRepository.countByShop_ShopId(shopId),
                    actionOutcomeRepository.countByShop_ShopId(shopId));
            log.info("LIVE_ACTION_OUTCOME_EVIDENCE outcomePersisted={} beforeAfterDeltaPresent={} evaluation={} duplicateFree={}",
                    ackOutcome.getId() != null,
                    !ackOutcome.getBeforeMetrics().isEmpty()
                            && !ackOutcome.getAfterMetrics().isEmpty()
                            && !ackOutcome.getDeltaMetrics().isEmpty(),
                    ackOutcome.getEvaluationResult(),
                    persistedOutcomes.size() == persistedOutcomes.stream().map(outcome -> outcome.getActionPlan().getId()).distinct().count());
        } finally {
            if (shopId != null) {
                clearShopSyncLocks(shopId);
            }
        }
    }

    private Long createActionPlan(String jwt, Long shopId, ActionPlanCreateRequest request) throws Exception {
        String response = mockMvc.perform(post("/api/shops/{shopId}/action-plans", shopId)
                        .header("Authorization", "Bearer " + jwt)
                        .contentType(APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();
        return objectMapper.readTree(response).get("id").asLong();
    }

    private JsonNode approveActionPlan(String jwt, Long shopId, Long actionPlanId) throws Exception {
        String response = mockMvc.perform(patch("/api/shops/{shopId}/action-plans/{actionPlanId}/approve", shopId, actionPlanId)
                        .header("Authorization", "Bearer " + jwt))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        return objectMapper.readTree(response);
    }

    private String liveWbToken() {
        return System.getenv("WB_API_KEY");
    }

    private void clearShopSyncLocks(Long shopId) {
        for (String key : List.of(
                "live-action-outcome:sync:cards:lock:" + shopId,
                "live-action-outcome:sync:stocks:lock:" + shopId,
                "live-action-outcome:sync:analytics:lock:" + shopId
        )) {
            redisTemplate.delete(key).block();
        }
    }
}
