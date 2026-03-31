package com.tuandev.wb_agent_be;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tuandev.wb_agent_be.domain.dto.seasonal.SeasonalOpportunityListResponse;
import com.tuandev.wb_agent_be.domain.dto.shop.ShopRequest;
import com.tuandev.wb_agent_be.domain.entity.UserRole;
import com.tuandev.wb_agent_be.domain.entity.UserStatus;
import com.tuandev.wb_agent_be.domain.entity.WbAnalyticsProductSnapshotEntity;
import com.tuandev.wb_agent_be.domain.entity.WbCardEntity;
import com.tuandev.wb_agent_be.domain.entity.WbCardSizeEntity;
import com.tuandev.wb_agent_be.domain.entity.WbSeasonalOpportunityEntity;
import com.tuandev.wb_agent_be.domain.entity.WbStockLevelEntity;
import com.tuandev.wb_agent_be.domain.entity.WbUserEntity;
import com.tuandev.wb_agent_be.domain.repository.WbAnalyticsProductHistoryRepository;
import com.tuandev.wb_agent_be.domain.repository.WbAnalyticsProductSnapshotRepository;
import com.tuandev.wb_agent_be.domain.repository.WbCardRepository;
import com.tuandev.wb_agent_be.domain.repository.WbCardSizeRepository;
import com.tuandev.wb_agent_be.domain.repository.WbSeasonalOpportunityRepository;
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
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:postgresql://localhost:5432/wb_agent?currentSchema=live_seasonal_verification",
        "spring.datasource.username=wb_user",
        "spring.datasource.password=wb_password",
        "spring.datasource.driver-class-name=org.postgresql.Driver",
        "spring.jpa.hibernate.ddl-auto=none",
        "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.PostgreSQLDialect",
        "spring.jpa.properties.hibernate.default_schema=live_seasonal_verification",
        "spring.flyway.enabled=true",
        "spring.flyway.default-schema=live_seasonal_verification",
        "spring.flyway.schemas=live_seasonal_verification",
        "spring.flyway.create-schemas=true",
        "sync.lock-prefix=live-seasonal",
        "wb.api.base-url=https://content-api.wildberries.ru",
        "wb.api.marketplace-base-url=https://marketplace-api.wildberries.ru",
        "wb.api.analytics-base-url=https://seller-analytics-api.wildberries.ru",
        "wb.api.timeout=30s"
})
class LiveSeasonalScoringVerificationTest {

    private static final Logger log = LoggerFactory.getLogger(LiveSeasonalScoringVerificationTest.class);
    private static final String LIVE_SCHEMA = "live_seasonal_verification";

    @Autowired
    private DataSource dataSource;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private MockMvc mockMvc;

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
    private WbSeasonalOpportunityRepository seasonalOpportunityRepository;

    @Autowired
    private WbSyncLogRepository syncLogRepository;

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
    private ReactiveStringRedisTemplate redisTemplate;

    @Test
    void verifyLiveSeasonalScoringFromRealSyncedShopData() throws Exception {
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

        WbUserEntity user = userRepository.save(WbUserEntity.builder()
                .email("live-seasonal-proof-" + UUID.randomUUID() + "@test.com")
                .passwordHash("hash")
                .role(UserRole.ROLE_SELLER)
                .status(UserStatus.ACTIVE)
                .build());

        Long shopId = null;
        try {
            ShopRequest request = new ShopRequest();
            request.setName("Live Seasonal Verification Shop " + UUID.randomUUID());
            request.setWbApiKey(token);
            shopId = shopService.createShop(user.getUserId(), request).getShopId();
            clearShopSyncLocks(shopId);

            cardsSyncService.syncCards(user.getUserId(), shopId, 10, true);

            List<WbCardSizeEntity> sizes = cardSizeRepository.findAllByCard_Shop_ShopIdOrderByChrtIdAsc(shopId).stream()
                    .limit(5)
                    .toList();
            assertFalse(sizes.isEmpty(), "Expected synced card sizes before live seasonal verification");

            stocksSyncService.syncStocks(user.getUserId(), shopId, sizes.size(), 1);
            analyticsSyncService.syncAnalytics(user.getUserId(), shopId, 5, 30, true);

            String jwt = jwtUtils.generateJwtToken(user.getEmail(), user.getUserId(), user.getRole().name());
            Long ownedShopId = shopId;

            String firstResponseJson = mockMvc.perform(get("/api/shops/{shopId}/seasonal-opportunities", shopId)
                            .header("Authorization", "Bearer " + jwt)
                            .param("sort", "SCORE_DESC")
                            .param("page", "0")
                            .param("size", "10"))
                    .andExpect(status().isOk())
                    .andReturn()
                    .getResponse()
                    .getContentAsString();

            SeasonalOpportunityListResponse firstResponse = objectMapper.readValue(firstResponseJson, SeasonalOpportunityListResponse.class);
            List<WbSeasonalOpportunityEntity> firstRows = seasonalOpportunityRepository.findAllByShop_ShopId(shopId);
            Set<Long> firstIds = firstRows.stream().map(WbSeasonalOpportunityEntity::getId).collect(Collectors.toSet());

            String secondResponseJson = mockMvc.perform(get("/api/shops/{shopId}/seasonal-opportunities", shopId)
                            .header("Authorization", "Bearer " + jwt)
                            .param("sort", "UPDATED_AT_DESC")
                            .param("page", "0")
                            .param("size", "10"))
                    .andExpect(status().isOk())
                    .andReturn()
                    .getResponse()
                    .getContentAsString();

            SeasonalOpportunityListResponse secondResponse = objectMapper.readValue(secondResponseJson, SeasonalOpportunityListResponse.class);
            List<WbCardEntity> cards = cardRepository.findAllByShop_ShopIdOrderByNmIdAsc(ownedShopId);
            List<WbStockLevelEntity> stockLevels = stockLevelRepository.findAllByShop_ShopIdOrderByWarehouse_WbWarehouseIdAscCardSize_ChrtIdAsc(ownedShopId);
            List<WbAnalyticsProductSnapshotEntity> snapshots = snapshotRepository.findAllByShop_ShopIdOrderByNmIdAsc(ownedShopId);
            List<WbSeasonalOpportunityEntity> secondRows = seasonalOpportunityRepository.findAllByShop_ShopId(ownedShopId);
            Set<Long> cardNmIds = cards.stream().map(WbCardEntity::getNmId).collect(Collectors.toSet());

            assertFalse(cards.isEmpty(), "Expected live cards for seasonal verification");
            assertFalse(stockLevels.isEmpty(), "Expected live stock levels for seasonal verification");
            assertFalse(snapshots.isEmpty(), "Expected live analytics snapshots for seasonal verification");
            assertFalse(firstRows.isEmpty(), "Expected persisted seasonal rows from live verification");
            assertEquals(firstRows.size(), firstRows.stream().map(WbSeasonalOpportunityEntity::getNmId).collect(Collectors.toSet()).size());
            assertEquals(firstIds, secondRows.stream().map(WbSeasonalOpportunityEntity::getId).collect(Collectors.toSet()));
            assertEquals(firstResponse.totalElements(), firstRows.size());
            assertEquals(firstRows.size(), secondRows.size());
            assertTrue(firstRows.stream().allMatch(row -> row.getShop().getShopId().equals(ownedShopId)));
            assertTrue(firstRows.stream().allMatch(row -> cardNmIds.contains(row.getNmId())));
            assertTrue(firstRows.stream().allMatch(row -> row.getScore() >= 0 && row.getScore() <= 100));
            assertFalse(secondResponse.items().isEmpty(), "Expected live seasonal response items");
            assertFalse(firstResponseJson.contains(token), "API response must not leak WB token");
            assertFalse(secondResponseJson.contains(token), "API response must not leak WB token");

            log.info("LIVE_SEASONAL_REQUEST_SCOPE shopId={} cardsLimit=10 stockSizeLimit=5 warehouseLimit=1 analyticsLimit=5 periodDays=30",
                    shopId);
            log.info("LIVE_SEASONAL_DB_STATE cards={} stockLevels={} analyticsSnapshots={} seasonalRows={}",
                    cards.size(), stockLevels.size(), snapshots.size(), firstRows.size());
            log.info("LIVE_SEASONAL_EVIDENCE returned={} persisted={} topType={} topTrend={} topScore={} topTitle={}",
                    firstResponse.items().size(),
                    firstRows.size(),
                    firstResponse.items().getFirst().seasonalType(),
                    firstResponse.items().getFirst().trendDirection(),
                    firstResponse.items().getFirst().score(),
                    firstResponse.items().getFirst().productTitle());
        } finally {
            if (shopId != null) {
                clearShopSyncLocks(shopId);
            } else {
                clearShopSyncLocks(1L);
            }
            if (shopId != null) {
                seasonalOpportunityRepository.deleteAll();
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

    private String liveToken() {
        String explicit = System.getenv("WB_LIVE_API_KEY");
        if (explicit != null && !explicit.isBlank()) {
            return explicit;
        }
        return System.getenv("WB_API_KEY");
    }

    private void clearShopSyncLocks(Long shopId) {
        redisTemplate.delete("live-seasonal:sync:cards:lock:" + shopId).block();
        redisTemplate.delete("live-seasonal:sync:stocks:lock:" + shopId).block();
        redisTemplate.delete("live-seasonal:sync:analytics:lock:" + shopId).block();
    }
}
