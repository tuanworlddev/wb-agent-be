package com.tuandev.wb_agent_be;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tuandev.wb_agent_be.domain.dto.action.ActionPlanCreateRequest;
import com.tuandev.wb_agent_be.domain.dto.shop.ShopRequest;
import com.tuandev.wb_agent_be.domain.entity.ActionPlanStatus;
import com.tuandev.wb_agent_be.domain.entity.ActionType;
import com.tuandev.wb_agent_be.domain.entity.AiAnalysisIntent;
import com.tuandev.wb_agent_be.domain.entity.RecommendationStatus;
import com.tuandev.wb_agent_be.domain.entity.SyncType;
import com.tuandev.wb_agent_be.domain.entity.UserRole;
import com.tuandev.wb_agent_be.domain.entity.UserStatus;
import com.tuandev.wb_agent_be.domain.entity.WbActionPlanEntity;
import com.tuandev.wb_agent_be.domain.entity.WbRecommendationEntity;
import com.tuandev.wb_agent_be.domain.entity.WbSyncStateEntity;
import com.tuandev.wb_agent_be.domain.entity.WbUserEntity;
import com.tuandev.wb_agent_be.domain.repository.WbActionPlanRepository;
import com.tuandev.wb_agent_be.domain.repository.WbAiAnalysisRequestRepository;
import com.tuandev.wb_agent_be.domain.repository.WbAiRecommendationRepository;
import com.tuandev.wb_agent_be.domain.repository.WbAnalyticsProductHistoryRepository;
import com.tuandev.wb_agent_be.domain.repository.WbAnalyticsProductSnapshotRepository;
import com.tuandev.wb_agent_be.domain.repository.WbCardRepository;
import com.tuandev.wb_agent_be.domain.repository.WbCardSizeRepository;
import com.tuandev.wb_agent_be.domain.repository.WbRecommendationRepository;
import com.tuandev.wb_agent_be.domain.repository.WbShopCredentialsRepository;
import com.tuandev.wb_agent_be.domain.repository.WbShopRepository;
import com.tuandev.wb_agent_be.domain.repository.WbStockLevelRepository;
import com.tuandev.wb_agent_be.domain.repository.WbStockSnapshotItemRepository;
import com.tuandev.wb_agent_be.domain.repository.WbSyncLogRepository;
import com.tuandev.wb_agent_be.domain.repository.WbSyncStateRepository;
import com.tuandev.wb_agent_be.domain.repository.WbUserRepository;
import com.tuandev.wb_agent_be.domain.repository.WbWarehouseRepository;
import com.tuandev.wb_agent_be.security.JwtUtils;
import com.tuandev.wb_agent_be.service.AnalyticsSyncService;
import com.tuandev.wb_agent_be.service.CardsSyncService;
import com.tuandev.wb_agent_be.service.ShopService;
import com.tuandev.wb_agent_be.service.StocksSyncService;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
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
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:postgresql://localhost:5432/wb_agent?currentSchema=live_action_plan_verification",
        "spring.datasource.username=wb_user",
        "spring.datasource.password=wb_password",
        "spring.datasource.driver-class-name=org.postgresql.Driver",
        "spring.jpa.hibernate.ddl-auto=none",
        "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.PostgreSQLDialect",
        "spring.jpa.properties.hibernate.default_schema=live_action_plan_verification",
        "spring.flyway.enabled=true",
        "spring.flyway.default-schema=live_action_plan_verification",
        "spring.flyway.schemas=live_action_plan_verification",
        "spring.flyway.create-schemas=true",
        "sync.lock-prefix=live-action-plan",
        "sync.scheduler.initial-delay=24h",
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
class LiveActionPlanVerificationTest {

    private static final Logger log = LoggerFactory.getLogger(LiveActionPlanVerificationTest.class);
    private static final String LIVE_SCHEMA = "live_action_plan_verification";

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
    private WbCardSizeRepository cardSizeRepository;

    @Autowired
    private WbWarehouseRepository warehouseRepository;

    @Autowired
    private WbStockLevelRepository stockLevelRepository;

    @Autowired
    private WbStockSnapshotItemRepository stockSnapshotItemRepository;

    @Autowired
    private WbAnalyticsProductSnapshotRepository snapshotRepository;

    @Autowired
    private WbAnalyticsProductHistoryRepository historyRepository;

    @Autowired
    private WbAiAnalysisRequestRepository analysisRequestRepository;

    @Autowired
    private WbAiRecommendationRepository aiRecommendationRepository;

    @Autowired
    private WbRecommendationRepository recommendationRepository;

    @Autowired
    private WbActionPlanRepository actionPlanRepository;

    @Autowired
    private WbSyncStateRepository syncStateRepository;

    @Autowired
    private WbSyncLogRepository syncLogRepository;

    @Autowired
    private ShopService shopService;

    @Autowired
    private CardsSyncService cardsSyncService;

    @Autowired
    private StocksSyncService stocksSyncService;

    @Autowired
    private AnalyticsSyncService analyticsSyncService;

    @Autowired
    private ReactiveStringRedisTemplate redisTemplate;

    @Test
    void verifyApprovalDrivenActionPlansAgainstRealShopData() throws Exception {
        String wbToken = liveWbToken();
        String geminiApiKey = liveGeminiApiKey();
        Assumptions.assumeTrue(wbToken != null && !wbToken.isBlank(), "WB live token is required");
        Assumptions.assumeTrue(geminiApiKey != null && !geminiApiKey.isBlank(), "Gemini API key is required");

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
                .email("live-action-plan-" + UUID.randomUUID() + "@test.com")
                .passwordHash("hash")
                .role(UserRole.ROLE_SELLER)
                .status(UserStatus.ACTIVE)
                .build());

        Long shopId = null;
        try {
            ShopRequest shopRequest = new ShopRequest();
            shopRequest.setName("Live Action Plan Shop " + UUID.randomUUID());
            shopRequest.setWbApiKey(wbToken);
            Long createdShopId = shopService.createShop(user.getUserId(), shopRequest).getShopId();
            shopId = createdShopId;
            clearShopSyncLocks(createdShopId);

            cardsSyncService.syncCards(user.getUserId(), createdShopId, 10, true);
            int sizeLimit = (int) cardSizeRepository.findAllByCard_Shop_ShopIdOrderByChrtIdAsc(createdShopId).stream().limit(5).count();
            stocksSyncService.syncStocks(user.getUserId(), createdShopId, sizeLimit, 1);
            analyticsSyncService.syncAnalytics(user.getUserId(), createdShopId, 5, 30, true);

            String jwt = jwtUtils.generateJwtToken(user.getEmail(), user.getUserId(), user.getRole().name());

            Long runAiActionPlanId = createActionPlan(jwt, createdShopId, new ActionPlanCreateRequest(
                    ActionType.RUN_AI_ANALYSIS,
                    createdShopId,
                    Map.of("intent", "INVENTORY_HEALTH", "windowDays", 30, "limit", 5, "filters", Map.of())
            ));

            JsonNode approvedAiAction = approveActionPlan(jwt, createdShopId, runAiActionPlanId);
            assertEquals("EXECUTED", approvedAiAction.get("status").asText());
            assertTrue(analysisRequestRepository.count() > 0);
            assertTrue(aiRecommendationRepository.count() > 0);
            assertTrue(recommendationRepository.count() > 0);

            WbRecommendationEntity recommendation = recommendationRepository.findAll().stream()
                    .filter(saved -> saved.getStatus() == RecommendationStatus.OPEN)
                    .findFirst()
                    .orElseThrow();

            Long ackActionPlanId = createActionPlan(jwt, createdShopId, new ActionPlanCreateRequest(
                    ActionType.ACK_RECOMMENDATION,
                    recommendation.getId(),
                    Map.of()
            ));
            JsonNode approvedAckAction = approveActionPlan(jwt, createdShopId, ackActionPlanId);
            assertEquals("EXECUTED", approvedAckAction.get("status").asText());
            assertEquals(RecommendationStatus.ACKNOWLEDGED, recommendationRepository.findById(recommendation.getId()).orElseThrow().getStatus());

            WbSyncStateEntity cardsStateBefore = syncStateRepository.findByShopIdAndSyncName(createdShopId, SyncType.CARDS.syncName()).orElseThrow();
            WbSyncStateEntity stocksStateBefore = syncStateRepository.findByShopIdAndSyncName(createdShopId, SyncType.STOCKS.syncName()).orElseThrow();
            WbSyncStateEntity analyticsStateBefore = syncStateRepository.findByShopIdAndSyncName(createdShopId, SyncType.ANALYTICS.syncName()).orElseThrow();
            OffsetDateTime cardsAttemptBefore = cardsStateBefore.getLastAttemptAt();
            OffsetDateTime stocksAttemptBefore = stocksStateBefore.getLastAttemptAt();
            OffsetDateTime analyticsAttemptBefore = analyticsStateBefore.getLastAttemptAt();

            Thread.sleep(1500L);

            Long refreshActionPlanId = createActionPlan(jwt, createdShopId, new ActionPlanCreateRequest(
                    ActionType.REFRESH_SYNC,
                    createdShopId,
                    Map.of("scope", "dashboard")
            ));
            JsonNode approvedRefreshAction = approveActionPlan(jwt, createdShopId, refreshActionPlanId);
            assertEquals("EXECUTED", approvedRefreshAction.get("status").asText());

            Long prepareActionPlanId = createActionPlan(jwt, createdShopId, new ActionPlanCreateRequest(
                    ActionType.PREPARE_LISTING_UPDATE,
                    cardRepository.findAllByShop_ShopIdOrderByNmIdAsc(createdShopId).getFirst().getId(),
                    Map.of()
            ));
            JsonNode approvedPrepareAction = approveActionPlan(jwt, createdShopId, prepareActionPlanId);
            assertEquals("APPROVED", approvedPrepareAction.get("status").asText());

            JsonNode completedPrepareAction = completeActionPlan(jwt, createdShopId, prepareActionPlanId);
            assertEquals("COMPLETED", completedPrepareAction.get("status").asText());
            assertEquals("SELLER_CONFIRMED", completedPrepareAction.path("execution_details").path("completionMode").asText());

            WbSyncStateEntity cardsStateAfter = syncStateRepository.findByShopIdAndSyncName(createdShopId, SyncType.CARDS.syncName()).orElseThrow();
            WbSyncStateEntity stocksStateAfter = syncStateRepository.findByShopIdAndSyncName(createdShopId, SyncType.STOCKS.syncName()).orElseThrow();
            WbSyncStateEntity analyticsStateAfter = syncStateRepository.findByShopIdAndSyncName(createdShopId, SyncType.ANALYTICS.syncName()).orElseThrow();
            assertNotNull(cardsStateAfter.getLastAttemptAt());
            assertNotNull(stocksStateAfter.getLastAttemptAt());
            assertNotNull(analyticsStateAfter.getLastAttemptAt());
            assertFalse(cardsStateAfter.getLastAttemptAt().isBefore(cardsAttemptBefore));
            assertFalse(stocksStateAfter.getLastAttemptAt().isBefore(stocksAttemptBefore));
            assertFalse(analyticsStateAfter.getLastAttemptAt().isBefore(analyticsAttemptBefore));

            List<WbActionPlanEntity> actionPlans = actionPlanRepository.findByShop_ShopId(createdShopId);
            assertEquals(4, actionPlans.size());
            assertTrue(actionPlans.stream().allMatch(plan -> plan.getApprovedAt() != null));
            assertTrue(actionPlans.stream().filter(plan -> plan.getStatus() == ActionPlanStatus.EXECUTED).allMatch(plan -> plan.getExecutedAt() != null));
            assertTrue(actionPlans.stream().anyMatch(plan -> plan.getStatus() == ActionPlanStatus.COMPLETED));
            String payloadJson = objectMapper.writeValueAsString(actionPlans.stream().map(WbActionPlanEntity::getProposedPayload).toList());
            assertFalse(payloadJson.contains(wbToken), "Action plan payloads must not contain WB token");
            assertFalse(payloadJson.contains(geminiApiKey), "Action plan payloads must not contain Gemini key");

            log.info("LIVE_ACTION_CENTER_EVIDENCE shopId={} openActions={} approvalRequired={} firstActionType={} firstExecutionMode={}",
                    shopId,
                    actionPlans.stream().filter(plan -> plan.getStatus() == ActionPlanStatus.PENDING_APPROVAL || plan.getStatus() == ActionPlanStatus.APPROVED).count(),
                    actionPlans.stream().filter(plan -> plan.getExecutionMode().name().equals("APPROVAL_REQUIRED")).count(),
                    actionPlans.getFirst().getActionType(),
                    actionPlans.getFirst().getExecutionMode());
            log.info("LIVE_ACTION_PLAN_RESULTS actionPlans={} analysisRequests={} aiRecommendations={} dashboardRecommendations={} cards={} stockLevels={} snapshots={} historyRows={}",
                    actionPlans.size(),
                    analysisRequestRepository.count(),
                    aiRecommendationRepository.count(),
                    recommendationRepository.count(),
                    cardRepository.countByShop_ShopId(createdShopId),
                    stockLevelRepository.countByShop_ShopId(createdShopId),
                    snapshotRepository.countByShop_ShopId(createdShopId),
                    historyRepository.countByShop_ShopId(createdShopId));
        } finally {
            if (shopId != null) {
                clearShopSyncLocks(shopId);
                actionPlanRepository.deleteAll();
                recommendationRepository.deleteAll();
                aiRecommendationRepository.deleteAll();
                analysisRequestRepository.deleteAll();
                historyRepository.deleteAll();
                snapshotRepository.deleteAll();
                stockSnapshotItemRepository.deleteAll();
                stockLevelRepository.deleteAll();
                warehouseRepository.deleteAll();
                cardSizeRepository.deleteAll();
                cardRepository.deleteAll();
                syncLogRepository.deleteAll();
                syncStateRepository.deleteAll();
                credentialsRepository.deleteAll();
                shopRepository.deleteById(shopId);
            }
            userRepository.deleteById(user.getUserId());
            flyway.clean();
        }
    }

    private Long createActionPlan(String jwt, Long shopId, ActionPlanCreateRequest request) throws Exception {
        String responseBody = mockMvc.perform(post("/api/shops/{shopId}/action-plans", shopId)
                        .header("Authorization", "Bearer " + jwt)
                        .contentType(APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();
        return objectMapper.readTree(responseBody).get("id").asLong();
    }

    private JsonNode approveActionPlan(String jwt, Long shopId, Long actionPlanId) throws Exception {
        String responseBody = mockMvc.perform(patch("/api/shops/{shopId}/action-plans/{actionPlanId}/approve", shopId, actionPlanId)
                        .header("Authorization", "Bearer " + jwt))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        return objectMapper.readTree(responseBody);
    }

    private JsonNode completeActionPlan(String jwt, Long shopId, Long actionPlanId) throws Exception {
        String responseBody = mockMvc.perform(patch("/api/shops/{shopId}/action-plans/{actionPlanId}/complete", shopId, actionPlanId)
                        .header("Authorization", "Bearer " + jwt))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        return objectMapper.readTree(responseBody);
    }

    private String liveWbToken() {
        String explicit = System.getenv("WB_LIVE_API_KEY");
        if (explicit != null && !explicit.isBlank()) {
            return explicit;
        }
        return System.getenv("WB_API_KEY");
    }

    private String liveGeminiApiKey() {
        String explicit = System.getenv("GEMINI_LIVE_API_KEY");
        if (explicit != null && !explicit.isBlank()) {
            return explicit;
        }
        return System.getenv("GEMINI_API_KEY");
    }

    private void clearShopSyncLocks(Long shopId) {
        redisTemplate.delete("live-action-plan:sync:cards:lock:" + shopId).block();
        redisTemplate.delete("live-action-plan:sync:stocks:lock:" + shopId).block();
        redisTemplate.delete("live-action-plan:sync:analytics:lock:" + shopId).block();
    }
}
