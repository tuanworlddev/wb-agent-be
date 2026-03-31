package com.tuandev.wb_agent_be;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tuandev.wb_agent_be.domain.dto.shop.ShopRequest;
import com.tuandev.wb_agent_be.domain.dto.shop.ShopResponse;
import com.tuandev.wb_agent_be.domain.dto.sync.SyncOverviewResponse;
import com.tuandev.wb_agent_be.domain.entity.SyncStatus;
import com.tuandev.wb_agent_be.domain.entity.UserRole;
import com.tuandev.wb_agent_be.domain.entity.UserStatus;
import com.tuandev.wb_agent_be.domain.entity.WbShopCredentialsEntity;
import com.tuandev.wb_agent_be.domain.entity.WbSyncLogEntity;
import com.tuandev.wb_agent_be.domain.entity.WbSyncStateEntity;
import com.tuandev.wb_agent_be.domain.entity.WbUserEntity;
import com.tuandev.wb_agent_be.domain.repository.WbAnalyticsProductHistoryRepository;
import com.tuandev.wb_agent_be.domain.repository.WbAnalyticsProductSnapshotRepository;
import com.tuandev.wb_agent_be.domain.repository.WbCardRepository;
import com.tuandev.wb_agent_be.domain.repository.WbCardSizeRepository;
import com.tuandev.wb_agent_be.domain.repository.WbShopCredentialsRepository;
import com.tuandev.wb_agent_be.domain.repository.WbStockLevelRepository;
import com.tuandev.wb_agent_be.domain.repository.WbSyncLogRepository;
import com.tuandev.wb_agent_be.domain.repository.WbSyncStateRepository;
import com.tuandev.wb_agent_be.domain.repository.WbWarehouseRepository;
import com.tuandev.wb_agent_be.security.JwtUtils;
import org.awaitility.Awaitility;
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
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:postgresql://localhost:5432/wb_agent?currentSchema=live_automatic_sync_verification",
        "spring.datasource.username=wb_user",
        "spring.datasource.password=wb_password",
        "spring.datasource.driver-class-name=org.postgresql.Driver",
        "spring.jpa.hibernate.ddl-auto=none",
        "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.PostgreSQLDialect",
        "spring.jpa.properties.hibernate.default_schema=live_automatic_sync_verification",
        "spring.flyway.enabled=true",
        "spring.flyway.default-schema=live_automatic_sync_verification",
        "spring.flyway.schemas=live_automatic_sync_verification",
        "spring.flyway.create-schemas=true",
        "sync.lock-prefix=live-auto-sync",
        "sync.scheduler.initial-delay=24h",
        "sync.cards.default-limit=10",
        "sync.cards.default-one-page=true",
        "sync.stocks.default-size-limit=5",
        "sync.stocks.default-warehouse-limit=1",
        "sync.analytics.default-limit=5",
        "sync.analytics.default-period-days=30",
        "sync.analytics.default-one-page=true",
        "wb.api.base-url=https://content-api.wildberries.ru",
        "wb.api.marketplace-base-url=https://marketplace-api.wildberries.ru",
        "wb.api.analytics-base-url=https://seller-analytics-api.wildberries.ru",
        "wb.api.timeout=30s"
})
class LiveAutomaticSyncVerificationTest {

    private static final Logger log = LoggerFactory.getLogger(LiveAutomaticSyncVerificationTest.class);
    private static final String LIVE_SCHEMA = "live_automatic_sync_verification";

    @Autowired
    private DataSource dataSource;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtUtils jwtUtils;

    @Autowired
    private WbCardRepository cardRepository;

    @Autowired
    private WbCardSizeRepository cardSizeRepository;

    @Autowired
    private WbWarehouseRepository warehouseRepository;

    @Autowired
    private WbStockLevelRepository stockLevelRepository;

    @Autowired
    private WbAnalyticsProductSnapshotRepository snapshotRepository;

    @Autowired
    private WbAnalyticsProductHistoryRepository historyRepository;

    @Autowired
    private WbShopCredentialsRepository credentialsRepository;

    @Autowired
    private WbSyncLogRepository syncLogRepository;

    @Autowired
    private WbSyncStateRepository syncStateRepository;

    @Autowired
    private com.tuandev.wb_agent_be.domain.repository.WbUserRepository userRepository;

    @Autowired
    private ReactiveStringRedisTemplate redisTemplate;

    @Test
    void verifyCreateShopTriggersAutomaticInitialSyncChain() throws Exception {
        String token = liveToken();
        Assumptions.assumeTrue(token != null && !token.isBlank(), "WB live token is required");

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

        try {
            WbUserEntity user = userRepository.save(WbUserEntity.builder()
                    .email("live-auto-sync-" + UUID.randomUUID() + "@test.com")
                    .passwordHash("hash")
                    .role(UserRole.ROLE_SELLER)
                    .status(UserStatus.ACTIVE)
                    .build());

            String jwt = jwtUtils.generateJwtToken(user.getEmail(), user.getUserId(), user.getRole().name());

            ShopRequest request = new ShopRequest();
            request.setName("Live Automatic Sync Shop " + UUID.randomUUID());
            request.setWbApiKey(token);

            String createResponseBody = mockMvc.perform(post("/api/shops")
                            .header("Authorization", "Bearer " + jwt)
                            .contentType(APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)))
                    .andExpect(status().isCreated())
                    .andReturn()
                    .getResponse()
                    .getContentAsString();

            ShopResponse createdShop = objectMapper.readValue(createResponseBody, ShopResponse.class);
            Long shopId = createdShop.getShopId();

            Awaitility.await()
                    .atMost(Duration.ofMinutes(4))
                    .pollInterval(Duration.ofSeconds(5))
                    .untilAsserted(() -> {
                        String statusJson = mockMvc.perform(get("/api/shops/{shopId}/sync/status", shopId)
                                        .header("Authorization", "Bearer " + jwt))
                                .andExpect(status().isOk())
                                .andReturn()
                                .getResponse()
                                .getContentAsString();

                        SyncOverviewResponse overview = objectMapper.readValue(statusJson, SyncOverviewResponse.class);
                        assertTrue(overview.initialSyncComplete());
                        assertEquals(SyncStatus.COMPLETED, overview.cards().status());
                        assertEquals(SyncStatus.COMPLETED, overview.inventory().status());
                        assertEquals(SyncStatus.COMPLETED, overview.analytics().status());
                    });

            SyncOverviewResponse overview = objectMapper.readValue(
                    mockMvc.perform(get("/api/shops/{shopId}/sync/status", shopId)
                                    .header("Authorization", "Bearer " + jwt))
                            .andExpect(status().isOk())
                            .andReturn()
                            .getResponse()
                            .getContentAsString(),
                    SyncOverviewResponse.class
            );

            long cards = cardRepository.countByShop_ShopId(shopId);
            long sizes = cardSizeRepository.countByCard_Shop_ShopId(shopId);
            long warehouses = warehouseRepository.countByShop_ShopId(shopId);
            long stockLevels = stockLevelRepository.countByShop_ShopId(shopId);
            long snapshots = snapshotRepository.countByShop_ShopId(shopId);
            long historyRows = historyRepository.countByShop_ShopId(shopId);

            assertTrue(cards > 0, "Expected cards from automatic initial sync");
            assertTrue(sizes > 0, "Expected card sizes from automatic initial sync");
            assertTrue(warehouses > 0, "Expected warehouses from automatic initial sync");
            assertTrue(stockLevels > 0, "Expected stock levels from automatic initial sync");
            assertTrue(snapshots > 0, "Expected analytics snapshots from automatic initial sync");
            assertTrue(historyRows > 0, "Expected analytics history from automatic initial sync");

            WbShopCredentialsEntity credentials = credentialsRepository.findByShop_ShopId(shopId).orElseThrow();
            assertNotNull(credentials.getWbApiKeyEncrypted());
            assertNotNull(credentials.getWbApiKeyMasked());
            assertNotEquals(token, credentials.getWbApiKeyEncrypted());
            assertFalse(credentials.getWbApiKeyEncrypted().contains(token));

            assertSyncState(shopId, "cards");
            assertSyncState(shopId, "stocks");
            assertSyncState(shopId, "analytics");

            assertSyncLogCompleted(shopId, "cards");
            assertSyncLogCompleted(shopId, "stocks");
            assertSyncLogCompleted(shopId, "analytics");

            log.info("LIVE_AUTO_SYNC_REQUEST shopId={} cardsLimit=10 cardsOnePage=true stockSizeLimit=5 warehouseLimit=1 analyticsLimit=5 analyticsPeriodDays=30 analyticsOnePage=true",
                    shopId);
            log.info("LIVE_AUTO_SYNC_STATUS initialSyncComplete={} cardsStatus={} inventoryStatus={} analyticsStatus={} cardsNext={} inventoryNext={} analyticsNext={}",
                    overview.initialSyncComplete(),
                    overview.cards().status(),
                    overview.inventory().status(),
                    overview.analytics().status(),
                    overview.cards().nextScheduledAt(),
                    overview.inventory().nextScheduledAt(),
                    overview.analytics().nextScheduledAt());
            log.info("LIVE_AUTO_SYNC_DB cards={} sizes={} warehouses={} stockLevels={} snapshots={} historyRows={}",
                    cards, sizes, warehouses, stockLevels, snapshots, historyRows);
        } finally {
            clearShopSyncLocks(1L);
            flyway.clean();
        }
    }

    private void assertSyncState(Long shopId, String syncName) {
        WbSyncStateEntity state = syncStateRepository.findByShopIdAndSyncName(shopId, syncName).orElseThrow();
        assertEquals(SyncStatus.COMPLETED, state.getStatus());
        assertNotNull(state.getLastAttemptAt());
        assertNotNull(state.getLastSuccessfulSyncAt());
        assertNotNull(state.getNextScheduledAt());
        assertNotNull(state.getStaleAfterAt());
        assertEquals(0, state.getFailureCount());
    }

    private void assertSyncLogCompleted(Long shopId, String syncName) {
        Optional<WbSyncLogEntity> logEntry = syncLogRepository.findTopByShop_ShopIdAndSyncNameOrderByStartedAtDesc(shopId, syncName);
        assertTrue(logEntry.isPresent(), "Expected sync log entry for " + syncName);
        assertEquals(SyncStatus.COMPLETED, logEntry.orElseThrow().getStatus());
    }

    private String liveToken() {
        String explicit = System.getenv("WB_LIVE_API_KEY");
        if (explicit != null && !explicit.isBlank()) {
            return explicit;
        }
        return System.getenv("WB_API_KEY");
    }

    private void clearShopSyncLocks(Long shopId) {
        redisTemplate.delete("live-auto-sync:sync:cards:lock:" + shopId).block();
        redisTemplate.delete("live-auto-sync:sync:stocks:lock:" + shopId).block();
        redisTemplate.delete("live-auto-sync:sync:analytics:lock:" + shopId).block();
    }
}
