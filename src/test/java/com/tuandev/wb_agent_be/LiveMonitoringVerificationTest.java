package com.tuandev.wb_agent_be;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tuandev.wb_agent_be.domain.dto.shop.ShopRequest;
import com.tuandev.wb_agent_be.domain.entity.ShopStatus;
import com.tuandev.wb_agent_be.domain.entity.SyncType;
import com.tuandev.wb_agent_be.domain.entity.UserRole;
import com.tuandev.wb_agent_be.domain.entity.UserStatus;
import com.tuandev.wb_agent_be.domain.entity.WbCardSizeEntity;
import com.tuandev.wb_agent_be.domain.entity.WbMonitoringStateEntity;
import com.tuandev.wb_agent_be.domain.entity.WbShopEntity;
import com.tuandev.wb_agent_be.domain.entity.WbSyncStateEntity;
import com.tuandev.wb_agent_be.domain.entity.WbUserEntity;
import com.tuandev.wb_agent_be.domain.repository.WbActionPlanRepository;
import com.tuandev.wb_agent_be.domain.repository.WbAnalyticsProductHistoryRepository;
import com.tuandev.wb_agent_be.domain.repository.WbAnalyticsProductSnapshotRepository;
import com.tuandev.wb_agent_be.domain.repository.WbCardRepository;
import com.tuandev.wb_agent_be.domain.repository.WbCardSizeRepository;
import com.tuandev.wb_agent_be.domain.repository.WbCompetitorChangeLogRepository;
import com.tuandev.wb_agent_be.domain.repository.WbCompetitorTargetRepository;
import com.tuandev.wb_agent_be.domain.repository.WbMonitoringStateRepository;
import com.tuandev.wb_agent_be.domain.repository.WbRecommendationRepository;
import com.tuandev.wb_agent_be.domain.repository.WbShopCredentialsRepository;
import com.tuandev.wb_agent_be.domain.repository.WbShopRepository;
import com.tuandev.wb_agent_be.domain.repository.WbStockLevelRepository;
import com.tuandev.wb_agent_be.domain.repository.WbStockSnapshotItemRepository;
import com.tuandev.wb_agent_be.domain.repository.WbStrategyRepository;
import com.tuandev.wb_agent_be.domain.repository.WbSyncStateRepository;
import com.tuandev.wb_agent_be.domain.repository.WbUserRepository;
import com.tuandev.wb_agent_be.domain.repository.WbWarehouseRepository;
import com.tuandev.wb_agent_be.security.JwtUtils;
import com.tuandev.wb_agent_be.service.AnalyticsSyncService;
import com.tuandev.wb_agent_be.service.CardsSyncService;
import com.tuandev.wb_agent_be.service.MonitoringLoopService;
import com.tuandev.wb_agent_be.service.ShopService;
import com.tuandev.wb_agent_be.service.StocksSyncService;
import org.awaitility.Awaitility;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Bean;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.core.task.SyncTaskExecutor;
import org.springframework.core.task.TaskExecutor;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import javax.sql.DataSource;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:postgresql://localhost:5432/wb_agent?currentSchema=live_monitoring_verification",
        "spring.datasource.username=wb_user",
        "spring.datasource.password=wb_password",
        "spring.datasource.driver-class-name=org.postgresql.Driver",
        "spring.jpa.hibernate.ddl-auto=none",
        "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.PostgreSQLDialect",
        "spring.jpa.properties.hibernate.default_schema=live_monitoring_verification",
        "spring.flyway.enabled=true",
        "spring.flyway.default-schema=live_monitoring_verification",
        "spring.flyway.schemas=live_monitoring_verification",
        "spring.flyway.create-schemas=true",
        "spring.main.allow-bean-definition-overriding=true",
        "sync.lock-prefix=live-monitoring",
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
        "competitor.request-delay=0ms",
        "competitor.stale-after=24h",
        "competitor.max-targets-per-refresh=1",
        "wb.api.base-url=https://content-api.wildberries.ru",
        "wb.api.marketplace-base-url=https://marketplace-api.wildberries.ru",
        "wb.api.analytics-base-url=https://seller-analytics-api.wildberries.ru",
        "wb.api.timeout=30s"
})
class LiveMonitoringVerificationTest {

    private static final Logger log = LoggerFactory.getLogger(LiveMonitoringVerificationTest.class);
    private static final String LIVE_SCHEMA = "live_monitoring_verification";

    @TestConfiguration
    static class LiveMonitoringTestConfig {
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
    private WbAnalyticsProductSnapshotRepository analyticsSnapshotRepository;
    @Autowired
    private WbAnalyticsProductHistoryRepository historyRepository;
    @Autowired
    private WbRecommendationRepository recommendationRepository;
    @Autowired
    private WbActionPlanRepository actionPlanRepository;
    @Autowired
    private WbMonitoringStateRepository monitoringStateRepository;
    @Autowired
    private WbCompetitorTargetRepository competitorTargetRepository;
    @Autowired
    private WbCompetitorChangeLogRepository competitorChangeLogRepository;
    @Autowired
    private WbStrategyRepository strategyRepository;
    @Autowired
    private WbSyncStateRepository syncStateRepository;
    @Autowired
    private ShopService shopService;
    @Autowired
    private CardsSyncService cardsSyncService;
    @Autowired
    private StocksSyncService stocksSyncService;
    @Autowired
    private AnalyticsSyncService analyticsSyncService;
    @Autowired
    private MonitoringLoopService monitoringLoopService;
    @Autowired
    private ReactiveStringRedisTemplate redisTemplate;

    @Test
    void verifyMonitoringLoopAgainstRealShopData() throws Exception {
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
        clearLocks(1L);

        WbUserEntity user = userRepository.save(WbUserEntity.builder()
                .email("live-monitoring-" + UUID.randomUUID() + "@test.com")
                .passwordHash("hash")
                .role(UserRole.ROLE_SELLER)
                .status(UserStatus.ACTIVE)
                .build());

        Long shopId = null;
        try {
            ShopRequest request = new ShopRequest();
            request.setName("Live Monitoring Shop " + UUID.randomUUID());
            request.setWbApiKey(wbToken);
            shopId = shopService.createShop(user.getUserId(), request).getShopId();
            clearLocks(shopId);

            cardsSyncService.syncCards(user.getUserId(), shopId, 10, true);
            List<WbCardSizeEntity> sizes = cardSizeRepository.findAllByCard_Shop_ShopIdOrderByChrtIdAsc(shopId).stream().limit(5).toList();
            stocksSyncService.syncStocks(user.getUserId(), shopId, sizes.size(), 1);
            analyticsSyncService.syncAnalytics(user.getUserId(), shopId, 5, 30, true);

            WbSyncStateEntity analyticsState = syncStateRepository.findByShopIdAndSyncName(shopId, SyncType.ANALYTICS.syncName())
                    .orElseThrow();
            analyticsState.setStaleAfterAt(OffsetDateTime.now().minusMinutes(1));
            syncStateRepository.save(analyticsState);

            monitoringLoopService.runMonitoringCycle(shopId);

            WbMonitoringStateEntity stateAfterFirstRun = monitoringStateRepository.findById(shopId).orElseThrow();
            long actionPlansAfterFirstRun = actionPlanRepository.countByShop_ShopId(shopId);
            long strategiesAfterFirstRun = strategyRepository.countByShop_ShopId(shopId);

            assertNotNull(stateAfterFirstRun.getLastMonitoredAt());
            assertFalse(stateAfterFirstRun.getLatestTriggeredActions().isEmpty(), "Expected safe actions or strategy generation");
            assertTrue(actionPlansAfterFirstRun > 0, "Expected action plans from monitoring");
            assertTrue(stateAfterFirstRun.getLatestTriggeredActions().stream()
                    .anyMatch(entry -> "refresh_sync".equals(String.valueOf(entry.get("kind")))),
                    "Expected monitoring to trigger a safe refresh action");

            monitoringLoopService.runMonitoringCycle(shopId);
            long actionPlansAfterSecondRun = actionPlanRepository.countByShop_ShopId(shopId);
            assertEqualsWithMessage(actionPlansAfterFirstRun, actionPlansAfterSecondRun, "Duplicate triggers should be suppressed on immediate rerun");

            String jwt = jwtUtils.generateJwtToken(user.getEmail(), user.getUserId(), user.getRole().name());
            String statusJson = mockMvc.perform(get("/api/shops/{shopId}/monitoring-status", shopId)
                            .header("Authorization", "Bearer " + jwt))
                    .andExpect(status().isOk())
                    .andReturn()
                    .getResponse()
                    .getContentAsString();
            JsonNode status = objectMapper.readTree(statusJson);

            assertTrue(status.get("staleDomains").isArray());
            assertFalse(statusJson.contains(wbToken), "Monitoring API must not leak WB token");

            final Long verifiedShopId = shopId;
            Awaitility.await().atMost(Duration.ofSeconds(20)).untilAsserted(() -> {
                WbMonitoringStateEntity persisted = monitoringStateRepository.findById(verifiedShopId).orElseThrow();
                assertNotNull(persisted.getUpdatedAt());
            });

            log.info("LIVE_MONITORING_REQUEST_SCOPE shopId={} cardsLimit=10 stockSizeLimit=5 warehouseLimit=1 analyticsLimit=5 periodDays=30 forcedStaleDomain=analytics competitorTargets=0",
                    shopId);
            log.info("LIVE_MONITORING_DB_STATE cards={} recommendations={} actionPlans={} monitoringRows={} strategies={} competitorTargets={} competitorChanges={}",
                    cardRepository.countByShop_ShopId(shopId),
                    recommendationRepository.countByShop_ShopId(shopId),
                    actionPlansAfterFirstRun,
                    monitoringStateRepository.count(),
                    strategiesAfterFirstRun,
                    competitorTargetRepository.countByShop_ShopIdAndIsActiveTrue(shopId),
                    competitorChangeLogRepository.countByShop_ShopIdAndObservedAtAfter(shopId, stateAfterFirstRun.getLastMonitoredAt().minusHours(1)));
            log.info("LIVE_MONITORING_EVIDENCE triggeredActions={} cooldownUntil={} lastMonitoredAt={}",
                    stateAfterFirstRun.getLatestTriggeredActions().size(),
                    stateAfterFirstRun.getCooldownUntil(),
                    stateAfterFirstRun.getLastMonitoredAt());
        } finally {
            clearLocks(shopId == null ? 1L : shopId);
        }
    }

    private void clearLocks(Long shopId) {
        if (shopId == null) {
            return;
        }
        List<String> keys = List.of(
                "live-monitoring:sync:cards:lock:" + shopId,
                "live-monitoring:sync:stocks:lock:" + shopId,
                "live-monitoring:sync:analytics:lock:" + shopId,
                "live-monitoring:sync:monitoring:lock:" + shopId
        );
        keys.forEach(key -> redisTemplate.opsForValue().delete(key).block());
    }

    private String liveWbToken() {
        String value = System.getenv("WB_API_KEY");
        return value == null || value.isBlank() ? null : value;
    }

    private void assertEqualsWithMessage(long expected, long actual, String message) {
        if (expected != actual) {
            throw new AssertionError(message + " expected=" + expected + " actual=" + actual);
        }
    }
}
