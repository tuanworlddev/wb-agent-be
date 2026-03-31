package com.tuandev.wb_agent_be;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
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
import com.tuandev.wb_agent_be.domain.entity.ShopStatus;
import com.tuandev.wb_agent_be.domain.entity.UserRole;
import com.tuandev.wb_agent_be.domain.entity.UserStatus;
import com.tuandev.wb_agent_be.domain.entity.WbActionOutcomeEntity;
import com.tuandev.wb_agent_be.domain.entity.WbActionPlanEntity;
import com.tuandev.wb_agent_be.domain.entity.WbAiAnalysisRequestEntity;
import com.tuandev.wb_agent_be.domain.entity.WbAiRecommendationEntity;
import com.tuandev.wb_agent_be.domain.entity.WbAnalyticsProductSnapshotEntity;
import com.tuandev.wb_agent_be.domain.entity.WbCardEntity;
import com.tuandev.wb_agent_be.domain.entity.WbCardSizeEntity;
import com.tuandev.wb_agent_be.domain.entity.WbRecommendationEntity;
import com.tuandev.wb_agent_be.domain.entity.WbShopEntity;
import com.tuandev.wb_agent_be.domain.entity.WbStockLevelEntity;
import com.tuandev.wb_agent_be.domain.entity.WbUserEntity;
import com.tuandev.wb_agent_be.domain.entity.WbWarehouseEntity;
import com.tuandev.wb_agent_be.domain.repository.WbActionOutcomeRepository;
import com.tuandev.wb_agent_be.domain.repository.WbActionPlanRepository;
import com.tuandev.wb_agent_be.domain.repository.WbAiAnalysisRequestRepository;
import com.tuandev.wb_agent_be.domain.repository.WbAiRecommendationRepository;
import com.tuandev.wb_agent_be.domain.repository.WbAnalyticsProductSnapshotRepository;
import com.tuandev.wb_agent_be.domain.repository.WbCardRepository;
import com.tuandev.wb_agent_be.domain.repository.WbRecommendationRepository;
import com.tuandev.wb_agent_be.domain.repository.WbShopRepository;
import com.tuandev.wb_agent_be.domain.repository.WbStockLevelRepository;
import com.tuandev.wb_agent_be.domain.repository.WbStrategyRepository;
import com.tuandev.wb_agent_be.domain.repository.WbUserRepository;
import com.tuandev.wb_agent_be.domain.repository.WbWarehouseRepository;
import com.tuandev.wb_agent_be.security.JwtUtils;
import com.tuandev.wb_agent_be.service.RecommendationService;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import javax.sql.DataSource;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.hamcrest.Matchers.greaterThan;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:postgresql://localhost:5432/wb_agent?currentSchema=live_closed_loop_learning_verification",
        "spring.datasource.username=wb_user",
        "spring.datasource.password=wb_password",
        "spring.datasource.driver-class-name=org.postgresql.Driver",
        "spring.jpa.hibernate.ddl-auto=none",
        "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.PostgreSQLDialect",
        "spring.jpa.properties.hibernate.default_schema=live_closed_loop_learning_verification",
        "spring.flyway.enabled=true",
        "spring.flyway.default-schema=live_closed_loop_learning_verification",
        "spring.flyway.schemas=live_closed_loop_learning_verification",
        "spring.flyway.create-schemas=true",
        "sync.scheduler.initial-delay=24h",
        "monitoring.scheduler.initial-delay=24h",
        "monitoring.scheduler.fixed-delay=24h"
})
class LiveClosedLoopLearningVerificationTest {

    private static final Logger log = LoggerFactory.getLogger(LiveClosedLoopLearningVerificationTest.class);
    private static final String LIVE_SCHEMA = "live_closed_loop_learning_verification";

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
    private WbShopRepository shopRepository;
    @Autowired
    private WbCardRepository cardRepository;
    @Autowired
    private WbWarehouseRepository warehouseRepository;
    @Autowired
    private WbStockLevelRepository stockLevelRepository;
    @Autowired
    private WbAnalyticsProductSnapshotRepository snapshotRepository;
    @Autowired
    private WbActionPlanRepository actionPlanRepository;
    @Autowired
    private WbActionOutcomeRepository actionOutcomeRepository;
    @Autowired
    private WbAiAnalysisRequestRepository analysisRequestRepository;
    @Autowired
    private WbAiRecommendationRepository aiRecommendationRepository;
    @Autowired
    private WbRecommendationRepository recommendationRepository;
    @Autowired
    private WbStrategyRepository strategyRepository;
    @Autowired
    private RecommendationService recommendationService;

    @Test
    void verifyClosedLoopLearningInfluencesStrategyAndRecommendations() throws Exception {
        Flyway flyway = Flyway.configure()
                .dataSource(dataSource)
                .defaultSchema(LIVE_SCHEMA)
                .schemas(LIVE_SCHEMA)
                .createSchemas(true)
                .cleanDisabled(false)
                .load();
        flyway.clean();
        flyway.migrate();

        WbUserEntity user = userRepository.save(WbUserEntity.builder()
                .email("live-closed-loop-" + UUID.randomUUID() + "@test.com")
                .passwordHash("hash")
                .role(UserRole.ROLE_SELLER)
                .status(UserStatus.ACTIVE)
                .build());
        String jwt = jwtUtils.generateJwtToken(user.getEmail(), user.getUserId(), user.getRole().name());

        WbShopEntity shop = shopRepository.save(WbShopEntity.builder()
                .user(user)
                .name("Live Closed Loop Shop")
                .status(ShopStatus.ACTIVE)
                .build());

        WbCardEntity card = new WbCardEntity();
        card.setShop(shop);
        card.setNmId(523533860L);
        card.setImtId(99887766L);
        card.setTitle("Closed Loop Coat");
        card.setDescription("Closed loop learning verification card");
        card.setIsActive(true);
        card.setCreatedAt(OffsetDateTime.parse("2026-03-31T00:00:00Z"));
        card.setUpdatedAt(OffsetDateTime.parse("2026-03-31T00:00:00Z"));
        card.setSyncedAt(OffsetDateTime.parse("2026-03-31T00:00:00Z"));

        WbCardSizeEntity size = new WbCardSizeEntity();
        size.setChrtId(9002001L);
        size.setTechSize("L");
        size.setWbSize("48");
        card.addSize(size);
        card = cardRepository.save(card);

        WbWarehouseEntity warehouse = new WbWarehouseEntity();
        warehouse.setShop(shop);
        warehouse.setWbWarehouseId(9001L);
        warehouse.setName("Primary");
        warehouse.setIsActive(true);
        warehouse.setSyncedAt(OffsetDateTime.parse("2026-03-31T00:00:00Z"));
        warehouse = warehouseRepository.save(warehouse);

        WbStockLevelEntity stock = new WbStockLevelEntity();
        stock.setShop(shop);
        stock.setWarehouse(warehouse);
        stock.setCard(card);
        stock.setCardSize(card.getSizes().getFirst());
        stock.setChrtId(card.getSizes().getFirst().getChrtId());
        stock.setAmount(0);
        stock.setSyncedAt(OffsetDateTime.parse("2026-03-31T00:00:00Z"));
        stockLevelRepository.save(stock);

        WbAnalyticsProductSnapshotEntity snapshot = new WbAnalyticsProductSnapshotEntity();
        snapshot.setShop(shop);
        snapshot.setCard(card);
        snapshot.setNmId(card.getNmId());
        snapshot.setTitle(card.getTitle());
        snapshot.setSelectedStartDate(LocalDate.parse("2026-03-01"));
        snapshot.setSelectedEndDate(LocalDate.parse("2026-03-30"));
        snapshot.setSelectedOpenCount(80L);
        snapshot.setSelectedCartCount(10L);
        snapshot.setSelectedOrderCount(3L);
        snapshot.setSelectedBuyoutCount(2L);
        snapshot.setSelectedAddToCartPercent(12);
        snapshot.setSelectedCartToOrderPercent(30);
        snapshot.setSelectedBuyoutPercent(66);
        snapshot.setCurrency("RUB");
        snapshot.setSyncedAt(OffsetDateTime.parse("2026-03-31T00:00:00Z"));
        snapshotRepository.save(snapshot);

        seedSuccessfulOutcome(shop, ActionType.REFRESH_SYNC, ActionPlanIntent.SYNC_OPERATIONS, ActionPlanRiskLevel.LOW, 1);
        seedSuccessfulOutcome(shop, ActionType.REFRESH_SYNC, ActionPlanIntent.SYNC_OPERATIONS, ActionPlanRiskLevel.LOW, 2);
        seedSuccessfulOutcome(shop, ActionType.REFRESH_SYNC, ActionPlanIntent.SYNC_OPERATIONS, ActionPlanRiskLevel.LOW, 3);
        seedSuccessfulOutcome(shop, ActionType.RUN_AI_ANALYSIS, ActionPlanIntent.AI_ANALYSIS, ActionPlanRiskLevel.MEDIUM, 4);
        seedSuccessfulOutcome(shop, ActionType.RUN_AI_ANALYSIS, ActionPlanIntent.AI_ANALYSIS, ActionPlanRiskLevel.MEDIUM, 5);
        seedSuccessfulOutcome(shop, ActionType.RUN_AI_ANALYSIS, ActionPlanIntent.AI_ANALYSIS, ActionPlanRiskLevel.MEDIUM, 6);

        WbAiAnalysisRequestEntity analysisRequest = new WbAiAnalysisRequestEntity();
        analysisRequest.setShop(shop);
        analysisRequest.setIntent(AiAnalysisIntent.INVENTORY_HEALTH);
        analysisRequest.setStatus(AiAnalysisStatus.COMPLETED);
        analysisRequest.setRequestedAt(OffsetDateTime.parse("2026-03-31T00:10:00Z"));
        analysisRequest.setCompletedAt(OffsetDateTime.parse("2026-03-31T00:10:05Z"));
        analysisRequest.setWindowDays(30);
        analysisRequest.setItemLimit(5);
        analysisRequest.setContextJson(Map.of("focusNmIds", List.of(card.getNmId())));
        analysisRequest = analysisRequestRepository.save(analysisRequest);

        WbAiRecommendationEntity aiRecommendation = new WbAiRecommendationEntity();
        aiRecommendation.setAnalysisRequest(analysisRequest);
        aiRecommendation.setShop(shop);
        aiRecommendation.setModelName("live-local");
        aiRecommendation.setSummary("Inventory pressure is rising on the core coat.");
        aiRecommendation.setKeyFindings(List.of("Stock is depleted on the core size."));
        aiRecommendation.setReasons(List.of("Demand remains while zero stock blocks conversion."));
        aiRecommendation.setSuggestedActions(List.of("Restock core sizes immediately."));
        aiRecommendation.setRiskLevel(AiRiskLevel.MEDIUM);
        aiRecommendation.setGeneratedAt(OffsetDateTime.parse("2026-03-31T00:10:05Z"));
        aiRecommendation = aiRecommendationRepository.save(aiRecommendation);

        WbRecommendationEntity recommendation = recommendationService.createRecommendations(shop, analysisRequest, aiRecommendation).getFirst();

        String strategyJson = mockMvc.perform(post("/api/shops/{shopId}/strategies/generate", shop.getShopId())
                        .header("Authorization", "Bearer " + jwt)
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].supporting_signals.learningBiasApplied", greaterThan(0)))
                .andExpect(jsonPath("$.items[0].supporting_signals.learningSignalCount", greaterThan(0)))
                .andReturn()
                .getResponse()
                .getContentAsString();

        JsonNode recommendationJson = objectMapper.readTree(mockMvc.perform(get("/api/shops/{shopId}/recommendations", shop.getShopId())
                        .header("Authorization", "Bearer " + jwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].learning_signal_count", greaterThan(0)))
                .andExpect(jsonPath("$.items[0].learning_confidence_adjustment", greaterThan(0)))
                .andReturn()
                .getResponse()
                .getContentAsString());

        assertEquals(2, recommendation.getLearningSignalCount());
        assertEquals(2, recommendation.getLearningConfidenceAdjustment());
        assertTrue(
                recommendation.getPriority().ordinal()
                        >= com.tuandev.wb_agent_be.domain.entity.RecommendationPriority.HIGH.ordinal()
        );
        assertTrue(strategyRepository.countByShop_ShopId(shop.getShopId()) >= 1);

        log.info(
                "LIVE_CLOSED_LOOP_LEARNING_EVIDENCE shopId={} strategyLearning={} recommendationPriority={} recommendationSignals={}",
                shop.getShopId(),
                objectMapper.readTree(strategyJson).path("items").get(0).path("supporting_signals").path("learningBiasApplied").asInt(),
                recommendation.getPriority(),
                recommendationJson.path("items").get(0).path("learning_signal_count").asInt()
        );
    }

    private void seedSuccessfulOutcome(WbShopEntity shop,
                                       ActionType actionType,
                                       ActionPlanIntent intent,
                                       ActionPlanRiskLevel riskLevel,
                                       int index) {
        OffsetDateTime base = OffsetDateTime.parse("2026-03-30T10:00:00Z").plusMinutes(index);

        WbActionPlanEntity plan = new WbActionPlanEntity();
        plan.setShop(shop);
        plan.setSourceType(ActionPlanSourceType.SYSTEM);
        plan.setIntent(intent);
        plan.setActionType(actionType);
        plan.setTargetType(ActionTargetType.SHOP);
        plan.setTargetId(shop.getShopId());
        plan.setTitle(actionType.name());
        plan.setReasonSummary("Historical learning seed");
        plan.setProposedPayload(Map.of("scope", actionType.name().toLowerCase()));
        plan.setRiskLevel(riskLevel);
        plan.setStatus(ActionPlanStatus.EXECUTED);
        plan.setCreatedAt(base);
        plan.setUpdatedAt(base.plusSeconds(30));
        plan.setApprovedAt(base.plusSeconds(10));
        plan.setExecutedAt(base.plusSeconds(30));
        plan = actionPlanRepository.save(plan);

        WbActionOutcomeEntity outcome = new WbActionOutcomeEntity();
        outcome.setActionPlan(plan);
        outcome.setShop(shop);
        outcome.setActionType(actionType);
        outcome.setBeforeMetrics(Map.of("recommendations", Map.of("openCount", 4), "inventory", Map.of("inventoryRiskLevel", "HIGH")));
        outcome.setAfterMetrics(Map.of("recommendations", Map.of("openCount", 3), "inventory", Map.of("inventoryRiskLevel", "MEDIUM")));
        outcome.setDeltaMetrics(Map.of("deltaOpenCount", -1, "riskImproved", true, "deltaOrderCount", 2));
        outcome.setEvaluationResult(ActionOutcomeEvaluationResult.SUCCESS);
        outcome.setEvaluationReason("Seeded successful outcome");
        outcome.setMeasuredFrom(base);
        outcome.setMeasuredTo(base.plusSeconds(30));
        outcome.setEvaluatedAt(base.plusSeconds(30));
        outcome.setReevaluationStatus(ActionOutcomeReevaluationStatus.COMPLETED);
        outcome.setReevaluationAttemptedAt(base.plusHours(6));
        outcome.setReevaluationResult(ActionOutcomeEvaluationResult.SUCCESS);
        outcome.setReevaluationReason("Delayed reevaluation stayed positive");
        outcome.setReevaluationMetrics(Map.of("recommendations", Map.of("openCount", 2)));
        outcome.setReevaluationDeltaMetrics(Map.of("deltaOpenCount", -1, "riskImproved", true, "deltaOrderCount", 1));
        outcome.setCreatedAt(base.plusSeconds(30));
        actionOutcomeRepository.save(outcome);
    }
}
