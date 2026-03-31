package com.tuandev.wb_agent_be;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tuandev.wb_agent_be.domain.dto.shop.ShopRequest;
import com.tuandev.wb_agent_be.domain.entity.ActionOutcomeEvaluationResult;
import com.tuandev.wb_agent_be.domain.entity.ActionPlanIntent;
import com.tuandev.wb_agent_be.domain.entity.ActionPlanRiskLevel;
import com.tuandev.wb_agent_be.domain.entity.ActionPlanSourceType;
import com.tuandev.wb_agent_be.domain.entity.ActionPlanStatus;
import com.tuandev.wb_agent_be.domain.entity.ActionTargetType;
import com.tuandev.wb_agent_be.domain.entity.ActionType;
import com.tuandev.wb_agent_be.domain.entity.AdsCandidateType;
import com.tuandev.wb_agent_be.domain.entity.AdsReadinessLevel;
import com.tuandev.wb_agent_be.domain.entity.ShopStatus;
import com.tuandev.wb_agent_be.domain.entity.UserRole;
import com.tuandev.wb_agent_be.domain.entity.UserStatus;
import com.tuandev.wb_agent_be.domain.entity.WbActionOutcomeEntity;
import com.tuandev.wb_agent_be.domain.entity.WbActionPlanEntity;
import com.tuandev.wb_agent_be.domain.entity.WbAdsIntelligenceEntity;
import com.tuandev.wb_agent_be.domain.entity.WbCardEntity;
import com.tuandev.wb_agent_be.domain.entity.WbShopEntity;
import com.tuandev.wb_agent_be.domain.entity.WbUserEntity;
import com.tuandev.wb_agent_be.domain.repository.WbActionOutcomeRepository;
import com.tuandev.wb_agent_be.domain.repository.WbActionPlanRepository;
import com.tuandev.wb_agent_be.domain.repository.WbAdsIntelligenceRepository;
import com.tuandev.wb_agent_be.domain.repository.WbCardRepository;
import com.tuandev.wb_agent_be.domain.repository.WbLearningSummaryRepository;
import com.tuandev.wb_agent_be.domain.repository.WbShopCredentialsRepository;
import com.tuandev.wb_agent_be.domain.repository.WbShopRepository;
import com.tuandev.wb_agent_be.domain.repository.WbStrategyActionPlanRepository;
import com.tuandev.wb_agent_be.domain.repository.WbStrategyRepository;
import com.tuandev.wb_agent_be.domain.repository.WbUserRepository;
import com.tuandev.wb_agent_be.security.JwtUtils;
import com.tuandev.wb_agent_be.service.ShopService;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Assumptions;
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
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:postgresql://localhost:5432/wb_agent?currentSchema=live_learning_verification",
        "spring.datasource.username=wb_user",
        "spring.datasource.password=wb_password",
        "spring.datasource.driver-class-name=org.postgresql.Driver",
        "spring.jpa.hibernate.ddl-auto=none",
        "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.PostgreSQLDialect",
        "spring.jpa.properties.hibernate.default_schema=live_learning_verification",
        "spring.flyway.enabled=true",
        "spring.flyway.default-schema=live_learning_verification",
        "spring.flyway.schemas=live_learning_verification",
        "spring.flyway.create-schemas=true",
        "sync.lock-prefix=live-learning",
        "sync.scheduler.initial-delay=24h",
        "monitoring.scheduler.initial-delay=24h",
        "monitoring.scheduler.fixed-delay=24h",
        "wb.api.base-url=https://content-api.wildberries.ru",
        "wb.api.marketplace-base-url=https://marketplace-api.wildberries.ru",
        "wb.api.analytics-base-url=https://seller-analytics-api.wildberries.ru",
        "wb.api.timeout=30s"
})
class LiveLearningSummaryVerificationTest {

    private static final Logger log = LoggerFactory.getLogger(LiveLearningSummaryVerificationTest.class);
    private static final String LIVE_SCHEMA = "live_learning_verification";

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
    private WbShopCredentialsRepository credentialsRepository;
    @Autowired
    private WbCardRepository cardRepository;
    @Autowired
    private WbAdsIntelligenceRepository adsIntelligenceRepository;
    @Autowired
    private WbActionPlanRepository actionPlanRepository;
    @Autowired
    private WbActionOutcomeRepository actionOutcomeRepository;
    @Autowired
    private WbLearningSummaryRepository learningSummaryRepository;
    @Autowired
    private WbStrategyActionPlanRepository strategyActionPlanRepository;
    @Autowired
    private WbStrategyRepository strategyRepository;
    @Autowired
    private ShopService shopService;

    @Test
    void verifyLiveLearningSummaryRefreshAndStrategyBias() throws Exception {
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

        WbUserEntity user = userRepository.save(WbUserEntity.builder()
                .email("live-learning-" + UUID.randomUUID() + "@test.com")
                .passwordHash("hash")
                .role(UserRole.ROLE_SELLER)
                .status(UserStatus.ACTIVE)
                .build());

        Long shopId = null;
        try {
            ShopRequest request = new ShopRequest();
            request.setName("Live Learning Shop " + UUID.randomUUID());
            request.setWbApiKey(wbToken);
            shopId = shopService.createShop(user.getUserId(), request).getShopId();
            String jwt = jwtUtils.generateJwtToken(user.getEmail(), user.getUserId(), user.getRole().name());
            WbShopEntity shop = shopRepository.findById(shopId).orElseThrow();

            WbCardEntity card = new WbCardEntity();
            card.setShop(shop);
            card.setNmId(880001L);
            card.setImtId(990001L);
            card.setTitle("Live Learning Coat");
            card.setDescription("Card used for live learning verification.");
            card.setIsActive(true);
            card.setCreatedAt(OffsetDateTime.parse("2026-03-30T05:00:00Z"));
            card.setUpdatedAt(OffsetDateTime.parse("2026-03-30T05:00:00Z"));
            card.setSyncedAt(OffsetDateTime.parse("2026-03-30T05:00:00Z"));
            card = cardRepository.save(card);

            WbAdsIntelligenceEntity ads = new WbAdsIntelligenceEntity();
            ads.setShop(shop);
            ads.setCard(card);
            ads.setNmId(card.getNmId());
            ads.setProductTitle(card.getTitle());
            ads.setCardActive(true);
            ads.setCandidateType(AdsCandidateType.DO_NOT_PROMOTE_LOW_STOCK);
            ads.setReadinessLevel(AdsReadinessLevel.BLOCKED);
            ads.setScore(12);
            ads.setReasonSummary("Blocked by low stock");
            ads.setSuggestedAction("Restock before promoting");
            ads.setSupportingSignals(Map.of("totalUnits", 0));
            ads.setCreatedAt(OffsetDateTime.parse("2026-03-30T05:01:00Z"));
            ads.setUpdatedAt(OffsetDateTime.parse("2026-03-30T05:01:00Z"));
            adsIntelligenceRepository.save(ads);

            for (int index = 0; index < 3; index++) {
                WbActionPlanEntity plan = new WbActionPlanEntity();
                plan.setShop(shop);
                plan.setSourceType(ActionPlanSourceType.SYSTEM);
                plan.setIntent(ActionPlanIntent.SYNC_OPERATIONS);
                plan.setActionType(ActionType.REFRESH_SYNC);
                plan.setTargetType(ActionTargetType.SHOP);
                plan.setTargetId(shopId);
                plan.setTitle("Refresh analytics");
                plan.setReasonSummary("Historical refresh action");
                plan.setProposedPayload(Map.of("scope", "analytics"));
                plan.setRiskLevel(ActionPlanRiskLevel.LOW);
                plan.setStatus(ActionPlanStatus.EXECUTED);
                plan.setCreatedAt(OffsetDateTime.parse("2026-03-30T05:10:0" + index + "Z"));
                plan.setUpdatedAt(OffsetDateTime.parse("2026-03-30T05:10:1" + index + "Z"));
                plan.setApprovedAt(OffsetDateTime.parse("2026-03-30T05:10:0" + index + "Z"));
                plan.setExecutedAt(OffsetDateTime.parse("2026-03-30T05:10:1" + index + "Z"));
                plan = actionPlanRepository.save(plan);

                WbActionOutcomeEntity outcome = new WbActionOutcomeEntity();
                outcome.setActionPlan(plan);
                outcome.setShop(shop);
                outcome.setActionType(ActionType.REFRESH_SYNC);
                outcome.setBeforeMetrics(Map.of("sync", Map.of("staleDomains", java.util.List.of("analytics"))));
                outcome.setAfterMetrics(Map.of("sync", Map.of("staleDomains", java.util.List.of())));
                outcome.setDeltaMetrics(Map.of(
                        "deltaOpenCount", 3 + index,
                        "beforeStaleDomains", java.util.List.of("analytics"),
                        "afterStaleDomains", java.util.List.of()
                ));
                outcome.setEvaluationResult(ActionOutcomeEvaluationResult.SUCCESS);
                outcome.setEvaluationReason("Refresh improved freshness");
                outcome.setMeasuredFrom(OffsetDateTime.parse("2026-03-30T05:10:0" + index + "Z"));
                outcome.setMeasuredTo(OffsetDateTime.parse("2026-03-30T05:10:1" + index + "Z"));
                outcome.setEvaluatedAt(OffsetDateTime.parse("2026-03-30T05:10:1" + index + "Z"));
                outcome.setCreatedAt(OffsetDateTime.parse("2026-03-30T05:10:1" + index + "Z"));
                actionOutcomeRepository.save(outcome);
            }

            String summaryJson = mockMvc.perform(get("/api/shops/{shopId}/learning-summary/ACTION_TYPE", shopId)
                            .param("scopeKey", "REFRESH_SYNC")
                            .header("Authorization", "Bearer " + jwt))
                    .andExpect(status().isOk())
                    .andReturn()
                    .getResponse()
                    .getContentAsString();
            JsonNode summary = objectMapper.readTree(summaryJson);
            assertFalse(summaryJson.contains(wbToken));
            assertEquals(1, summary.path("total_elements").asInt());
            assertEquals("REFRESH_SYNC", summary.path("items").get(0).path("learning_scope_key").asText());
            assertEquals(3, summary.path("items").get(0).path("success_count").asInt());
            assertEquals(1.0D, summary.path("items").get(0).path("success_rate").asDouble());

            String secondSummaryJson = mockMvc.perform(get("/api/shops/{shopId}/learning-summary", shopId)
                            .header("Authorization", "Bearer " + jwt))
                    .andExpect(status().isOk())
                    .andReturn()
                    .getResponse()
                    .getContentAsString();
            assertFalse(secondSummaryJson.contains(wbToken));
            assertEquals(3L, learningSummaryRepository.countByShop_ShopId(shopId));
            assertEquals(1, learningSummaryRepository.findByShop_ShopIdAndScopeType(shopId, com.tuandev.wb_agent_be.domain.entity.LearningScopeType.ACTION_TYPE).size());
            assertEquals(1, learningSummaryRepository.findByShop_ShopIdAndScopeType(shopId, com.tuandev.wb_agent_be.domain.entity.LearningScopeType.INTENT).size());
            assertEquals(1, learningSummaryRepository.findByShop_ShopIdAndScopeType(shopId, com.tuandev.wb_agent_be.domain.entity.LearningScopeType.RISK_LEVEL).size());

            String strategyJson = mockMvc.perform(post("/api/shops/{shopId}/strategies/generate", shopId)
                            .header("Authorization", "Bearer " + jwt)
                            .contentType(MediaType.APPLICATION_JSON))
                    .andExpect(status().isOk())
                    .andReturn()
                    .getResponse()
                    .getContentAsString();
            assertFalse(strategyJson.contains(wbToken));
            JsonNode strategy = objectMapper.readTree(strategyJson).path("items").get(0);
            assertEquals("RECOVERY", strategy.path("strategy_type").asText());
            assertEquals(76, strategy.path("priority_score").asInt());
            assertEquals(4, strategy.path("supporting_signals").path("learningBiasApplied").asInt());
            assertEquals("REFRESH_SYNC", strategy.path("supporting_signals").path("learningScopesUsed").get(0).asText());

            log.info("LIVE_LEARNING_REQUEST_SCOPE shopId={} wbValidationOnly=true seededActionPlans=3 scope=REFRESH_SYNC",
                    shopId);
            log.info("LIVE_LEARNING_DB_STATE actionPlans={} outcomes={} learningRows={} strategies={}",
                    actionPlanRepository.countByShop_ShopId(shopId),
                    actionOutcomeRepository.countByShop_ShopId(shopId),
                    learningSummaryRepository.countByShop_ShopId(shopId),
                    strategyRepository.countByShop_ShopId(shopId));
            log.info("LIVE_LEARNING_EVIDENCE successRate={} biasApplied={} duplicateFree={}",
                    summary.path("items").get(0).path("success_rate").asDouble(),
                    strategy.path("supporting_signals").path("learningBiasApplied").asInt(),
                    learningSummaryRepository.countByShop_ShopId(shopId) == 3L);
        } finally {
            if (shopId != null) {
                actionOutcomeRepository.deleteAll();
                strategyActionPlanRepository.deleteAll();
                strategyRepository.deleteAll();
                learningSummaryRepository.deleteAll();
                actionPlanRepository.deleteAll();
                adsIntelligenceRepository.deleteAll();
                cardRepository.deleteAll();
                credentialsRepository.deleteAll();
                shopRepository.deleteById(shopId);
            }
            userRepository.deleteById(user.getUserId());
            flyway.clean();
        }
    }

    private String liveWbToken() {
        return System.getenv("WB_API_KEY");
    }
}
