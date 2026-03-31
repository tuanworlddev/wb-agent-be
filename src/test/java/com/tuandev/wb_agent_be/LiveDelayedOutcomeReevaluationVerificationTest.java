package com.tuandev.wb_agent_be;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tuandev.wb_agent_be.domain.entity.ActionExecutionMode;
import com.tuandev.wb_agent_be.domain.entity.ActionOutcomeEvaluationResult;
import com.tuandev.wb_agent_be.domain.entity.ActionOutcomeReevaluationStatus;
import com.tuandev.wb_agent_be.domain.entity.ActionPlanIntent;
import com.tuandev.wb_agent_be.domain.entity.ActionPlanRiskLevel;
import com.tuandev.wb_agent_be.domain.entity.ActionPlanSourceType;
import com.tuandev.wb_agent_be.domain.entity.ActionPlanStatus;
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
import com.tuandev.wb_agent_be.domain.entity.WbActionOutcomeEntity;
import com.tuandev.wb_agent_be.domain.entity.WbActionPlanEntity;
import com.tuandev.wb_agent_be.domain.entity.WbAiAnalysisRequestEntity;
import com.tuandev.wb_agent_be.domain.entity.WbAiRecommendationEntity;
import com.tuandev.wb_agent_be.domain.entity.WbRecommendationEntity;
import com.tuandev.wb_agent_be.domain.entity.WbShopEntity;
import com.tuandev.wb_agent_be.domain.entity.WbUserEntity;
import com.tuandev.wb_agent_be.domain.entity.WorkflowBusinessKeyType;
import com.tuandev.wb_agent_be.domain.entity.WorkflowInstanceStatus;
import com.tuandev.wb_agent_be.domain.entity.WorkflowType;
import com.tuandev.wb_agent_be.domain.repository.WbActionOutcomeRepository;
import com.tuandev.wb_agent_be.domain.repository.WbActionPlanRepository;
import com.tuandev.wb_agent_be.domain.repository.WbAiAnalysisRequestRepository;
import com.tuandev.wb_agent_be.domain.repository.WbAiRecommendationRepository;
import com.tuandev.wb_agent_be.domain.repository.WbRecommendationRepository;
import com.tuandev.wb_agent_be.domain.repository.WbShopRepository;
import com.tuandev.wb_agent_be.domain.repository.WbUserRepository;
import com.tuandev.wb_agent_be.domain.repository.WbWorkflowInstanceRepository;
import com.tuandev.wb_agent_be.security.JwtUtils;
import com.tuandev.wb_agent_be.service.DurableWorkflowLauncherService;
import org.awaitility.Awaitility;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import javax.sql.DataSource;
import java.sql.Connection;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:postgresql://localhost:5432/wb_agent?currentSchema=live_delayed_outcome_reevaluation_verification",
        "spring.datasource.username=wb_user",
        "spring.datasource.password=wb_password",
        "spring.datasource.driver-class-name=org.postgresql.Driver",
        "spring.datasource.hikari.maximum-pool-size=2",
        "spring.datasource.hikari.minimum-idle=0",
        "spring.jpa.hibernate.ddl-auto=none",
        "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.PostgreSQLDialect",
        "spring.jpa.properties.hibernate.default_schema=live_delayed_outcome_reevaluation_verification",
        "spring.flyway.enabled=true",
        "spring.flyway.default-schema=live_delayed_outcome_reevaluation_verification",
        "spring.flyway.schemas=live_delayed_outcome_reevaluation_verification",
        "spring.flyway.create-schemas=true",
        "workflows.temporal.enabled=true",
        "workflows.temporal.target=localhost:7233",
        "workflows.temporal.namespace=default",
        "workflows.temporal.outcome-reevaluation-task-queue=wb-outcome-reevaluation-live",
        "workflows.temporal.worker-auto-start=true"
})
class LiveDelayedOutcomeReevaluationVerificationTest {

    private static final Logger log = LoggerFactory.getLogger(LiveDelayedOutcomeReevaluationVerificationTest.class);
    private static final String LIVE_SCHEMA = "live_delayed_outcome_reevaluation_verification";

    @Autowired
    private DataSource dataSource;
    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private JwtUtils jwtUtils;
    @Autowired
    private DurableWorkflowLauncherService durableWorkflowLauncherService;
    @Autowired
    private WbUserRepository userRepository;
    @Autowired
    private WbShopRepository shopRepository;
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
    private WbWorkflowInstanceRepository workflowInstanceRepository;

    @Test
    void verifyDelayedOutcomeReevaluationWorkflowRunsEndToEnd() throws Exception {
        Assumptions.assumeTrue(canOpenDatabaseConnection(), "PostgreSQL client capacity unavailable for live delayed outcome verification");

        Flyway flyway = Flyway.configure()
                .dataSource(dataSource)
                .defaultSchema(LIVE_SCHEMA)
                .schemas(LIVE_SCHEMA)
                .createSchemas(true)
                .cleanDisabled(false)
                .load();
        try {
            flyway.clean();
            flyway.migrate();
        } catch (Exception ex) {
            Assumptions.assumeFalse(isTooManyClients(ex), "PostgreSQL client capacity unavailable for live delayed outcome verification");
            throw ex;
        }

        workflowInstanceRepository.deleteAll();
        actionOutcomeRepository.deleteAll();
        actionPlanRepository.deleteAll();
        recommendationRepository.deleteAll();
        aiRecommendationRepository.deleteAll();
        analysisRequestRepository.deleteAll();
        shopRepository.deleteAll();
        userRepository.deleteAll();

        WbUserEntity admin = userRepository.save(WbUserEntity.builder()
                .email("live-delayed-admin-" + UUID.randomUUID() + "@test.com")
                .passwordHash("hash")
                .role(UserRole.ROLE_ADMIN)
                .status(UserStatus.ACTIVE)
                .build());
        WbUserEntity seller = userRepository.save(WbUserEntity.builder()
                .email("live-delayed-seller-" + UUID.randomUUID() + "@test.com")
                .passwordHash("hash")
                .role(UserRole.ROLE_SELLER)
                .status(UserStatus.ACTIVE)
                .build());
        String adminJwt = jwtUtils.generateJwtToken(admin.getEmail(), admin.getUserId(), admin.getRole().name());
        String sellerJwt = jwtUtils.generateJwtToken(seller.getEmail(), seller.getUserId(), seller.getRole().name());

        WbShopEntity shop = shopRepository.save(WbShopEntity.builder()
                .user(seller)
                .name("Live delayed outcome shop")
                .status(ShopStatus.ACTIVE)
                .build());

        OffsetDateTime now = OffsetDateTime.now();
        WbAiAnalysisRequestEntity analysisRequest = new WbAiAnalysisRequestEntity();
        analysisRequest.setShop(shop);
        analysisRequest.setIntent(AiAnalysisIntent.INVENTORY_HEALTH);
        analysisRequest.setStatus(AiAnalysisStatus.COMPLETED);
        analysisRequest.setWindowDays(7);
        analysisRequest.setItemLimit(10);
        analysisRequest.setContextJson(Map.of("source", "live-delayed-test"));
        analysisRequest.setRequestedAt(now.minusHours(3));
        analysisRequest.setCompletedAt(now.minusHours(3).plusMinutes(5));
        analysisRequest = analysisRequestRepository.save(analysisRequest);

        WbAiRecommendationEntity aiRecommendation = new WbAiRecommendationEntity();
        aiRecommendation.setAnalysisRequest(analysisRequest);
        aiRecommendation.setShop(shop);
        aiRecommendation.setModelName("gemini-2.5-pro");
        aiRecommendation.setSummary("Inventory recommendation summary");
        aiRecommendation.setKeyFindings(List.of("Finding"));
        aiRecommendation.setReasons(List.of("Reason"));
        aiRecommendation.setSuggestedActions(List.of("Action"));
        aiRecommendation.setRiskLevel(AiRiskLevel.MEDIUM);
        aiRecommendation.setRawResponse(Map.of("source", "live-delayed-test"));
        aiRecommendation.setGeneratedAt(now.minusHours(3).plusMinutes(5));
        aiRecommendation = aiRecommendationRepository.save(aiRecommendation);

        WbRecommendationEntity acknowledgedTarget = recommendation(
                shop,
                analysisRequest,
                aiRecommendation,
                RecommendationPriority.CRITICAL,
                RecommendationStatus.ACKNOWLEDGED,
                "ack-target"
        );
        acknowledgedTarget = recommendationRepository.save(acknowledgedTarget);
        recommendationRepository.save(recommendation(
                shop,
                analysisRequest,
                aiRecommendation,
                RecommendationPriority.MEDIUM,
                RecommendationStatus.OPEN,
                "open-followup"
        ));

        WbActionPlanEntity actionPlan = new WbActionPlanEntity();
        actionPlan.setShop(shop);
        actionPlan.setSourceType(ActionPlanSourceType.SYSTEM);
        actionPlan.setIntent(ActionPlanIntent.RECOMMENDATION_MANAGEMENT);
        actionPlan.setActionType(ActionType.ACK_RECOMMENDATION);
        actionPlan.setTargetType(ActionTargetType.RECOMMENDATION);
        actionPlan.setTargetId(acknowledgedTarget.getId());
        actionPlan.setTitle("Acknowledge recommendation");
        actionPlan.setReasonSummary("Live delayed reevaluation proof");
        actionPlan.setProposedPayload(Map.of("recommendationId", acknowledgedTarget.getId()));
        actionPlan.setRiskLevel(ActionPlanRiskLevel.LOW);
        actionPlan.setStatus(ActionPlanStatus.EXECUTED);
        actionPlan.setExecutionMode(ActionExecutionMode.APPROVAL_REQUIRED);
        actionPlan.setPolicyDetails(Map.of("policySource", "LIVE_DELAYED_TEST"));
        actionPlan.setCreatedAt(now.minusMinutes(5));
        actionPlan.setUpdatedAt(now.minusMinutes(4));
        actionPlan.setApprovedAt(now.minusMinutes(4));
        actionPlan.setApprovedByUserId(seller.getUserId());
        actionPlan.setExecutedAt(now.minusMinutes(4));
        actionPlan.setExecutionDetails(Map.of("result", "acknowledged"));
        actionPlan = actionPlanRepository.save(actionPlan);

        WbActionOutcomeEntity outcome = new WbActionOutcomeEntity();
        outcome.setActionPlan(actionPlan);
        outcome.setShop(shop);
        outcome.setActionType(ActionType.ACK_RECOMMENDATION);
        outcome.setBeforeMetrics(Map.of(
                "recommendations", Map.of("openCount", 3L, "criticalOpenCount", 1L, "targetStatus", "OPEN")
        ));
        outcome.setAfterMetrics(Map.of(
                "recommendations", Map.of("openCount", 2L, "criticalOpenCount", 1L, "targetStatus", "ACKNOWLEDGED"),
                "inventory", Map.of("inventoryRiskLevel", "HIGH")
        ));
        outcome.setDeltaMetrics(Map.of(
                "beforeRecommendationStatus", "OPEN",
                "afterRecommendationStatus", "ACKNOWLEDGED",
                "beforeRiskLevel", "HIGH",
                "afterRiskLevel", "HIGH",
                "riskImproved", false
        ));
        outcome.setEvaluationResult(ActionOutcomeEvaluationResult.SUCCESS);
        outcome.setEvaluationReason("Recommendation status moved from OPEN to ACKNOWLEDGED.");
        outcome.setMeasuredFrom(now.minusMinutes(5));
        outcome.setMeasuredTo(now.minusMinutes(4));
        outcome.setEvaluatedAt(now.minusMinutes(4));
        outcome.setReevaluationDueAt(now.plusSeconds(2));
        outcome.setReevaluationStatus(ActionOutcomeReevaluationStatus.PENDING);
        outcome.setCreatedAt(now.minusMinutes(5));
        outcome = actionOutcomeRepository.save(outcome);

        assertTrue(durableWorkflowLauncherService.launchDelayedOutcomeReevaluationWorkflow(outcome.getId(), "live-verification"));

        Long outcomeId = outcome.getId();
        Awaitility.await()
                .atMost(Duration.ofSeconds(45))
                .pollInterval(Duration.ofSeconds(2))
                .untilAsserted(() -> {
                    var workflow = workflowInstanceRepository
                            .findByWorkflowTypeAndBusinessKeyTypeAndBusinessKeyValue(
                                    WorkflowType.DELAYED_OUTCOME_REEVALUATION,
                                    WorkflowBusinessKeyType.ACTION_OUTCOME,
                                    String.valueOf(outcomeId)
                            )
                            .orElseThrow();
                    assertTrue(workflow.getStatus() == WorkflowInstanceStatus.STARTING
                            || workflow.getStatus() == WorkflowInstanceStatus.RUNNING
                            || workflow.getStatus() == WorkflowInstanceStatus.COMPLETED);
                });

        Awaitility.await()
                .atMost(Duration.ofSeconds(60))
                .pollInterval(Duration.ofSeconds(2))
                .untilAsserted(() -> {
                    WbActionOutcomeEntity refreshed = actionOutcomeRepository.findById(outcomeId).orElseThrow();
                    assertEquals(ActionOutcomeReevaluationStatus.COMPLETED, refreshed.getReevaluationStatus());
                    assertEquals(ActionOutcomeEvaluationResult.SUCCESS, refreshed.getReevaluationResult());
                    assertNotNull(refreshed.getReevaluationAttemptedAt());
                    assertTrue(refreshed.getReevaluationMetrics() != null && !refreshed.getReevaluationMetrics().isEmpty());
                    assertTrue(refreshed.getReevaluationDeltaMetrics() != null && !refreshed.getReevaluationDeltaMetrics().isEmpty());
                });

        String workflowJson = mockMvc.perform(get("/api/admin/workflows/delayed-outcome-reevaluation/{outcomeId}", outcomeId)
                        .header("Authorization", "Bearer " + adminJwt))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        JsonNode workflowStatus = objectMapper.readTree(workflowJson);
        assertEquals("DELAYED_OUTCOME_REEVALUATION", workflowStatus.get("workflowType").asText());
        assertEquals("COMPLETED", workflowStatus.get("status").asText());

        String sellerOutcomeJson = mockMvc.perform(get("/api/shops/{shopId}/action-outcomes/{outcomeId}", shop.getShopId(), outcomeId)
                        .header("Authorization", "Bearer " + sellerJwt))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        JsonNode sellerOutcome = objectMapper.readTree(sellerOutcomeJson);
        assertEquals("COMPLETED", sellerOutcome.get("reevaluation_status").asText());
        assertEquals("SUCCESS", sellerOutcome.get("reevaluation_result").asText());

        log.info("LIVE_DELAYED_OUTCOME_EVIDENCE outcomeId={} workflowStatus={} reevaluationStatus={} reevaluationResult={} openRecommendations={}",
                outcomeId,
                workflowStatus.get("status").asText(),
                sellerOutcome.get("reevaluation_status").asText(),
                sellerOutcome.get("reevaluation_result").asText(),
                recommendationRepository.countByShop_ShopIdAndStatus(shop.getShopId(), RecommendationStatus.OPEN));
    }

    private WbRecommendationEntity recommendation(WbShopEntity shop,
                                                  WbAiAnalysisRequestEntity analysisRequest,
                                                  WbAiRecommendationEntity aiRecommendation,
                                                  RecommendationPriority priority,
                                                  RecommendationStatus status,
                                                  String dedupeKey) {
        WbRecommendationEntity recommendation = new WbRecommendationEntity();
        recommendation.setShop(shop);
        recommendation.setAnalysisRequest(analysisRequest);
        recommendation.setAiRecommendation(aiRecommendation);
        recommendation.setIntent(AiAnalysisIntent.INVENTORY_HEALTH);
        recommendation.setPriority(priority);
        recommendation.setRiskLevel(AiRiskLevel.MEDIUM);
        recommendation.setStatus(status);
        recommendation.setTitle("Recommendation " + dedupeKey);
        recommendation.setSummary("Summary " + dedupeKey);
        recommendation.setReason("Reason " + dedupeKey);
        recommendation.setSuggestedAction("Action " + dedupeKey);
        recommendation.setDedupeKey("dedupe-" + dedupeKey);
        recommendation.setCreatedAt(OffsetDateTime.now().minusHours(1));
        recommendation.setUpdatedAt(OffsetDateTime.now().minusHours(1));
        if (status != RecommendationStatus.OPEN) {
            recommendation.setResolvedAt(OffsetDateTime.now().minusMinutes(30));
        }
        return recommendation;
    }

    private boolean canOpenDatabaseConnection() {
        try (Connection ignored = dataSource.getConnection()) {
            return true;
        } catch (Exception ex) {
            log.warn("Skipping live delayed outcome verification because the database is at client capacity: {}", ex.getMessage());
            return false;
        }
    }

    private boolean isTooManyClients(Throwable throwable) {
        Throwable current = throwable;
        while (current != null) {
            String message = current.getMessage();
            if (message != null && message.toLowerCase().contains("too many clients")) {
                log.warn("Skipping live delayed outcome verification because Flyway could not obtain a database connection: {}", message);
                return true;
            }
            current = current.getCause();
        }
        return false;
    }
}
