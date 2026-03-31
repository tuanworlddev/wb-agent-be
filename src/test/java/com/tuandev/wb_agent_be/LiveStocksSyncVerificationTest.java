package com.tuandev.wb_agent_be;

import com.tuandev.wb_agent_be.domain.dto.shop.ShopRequest;
import com.tuandev.wb_agent_be.domain.entity.SyncStatus;
import com.tuandev.wb_agent_be.domain.entity.UserRole;
import com.tuandev.wb_agent_be.domain.entity.UserStatus;
import com.tuandev.wb_agent_be.domain.entity.WbCardSizeEntity;
import com.tuandev.wb_agent_be.domain.entity.WbShopCredentialsEntity;
import com.tuandev.wb_agent_be.domain.entity.WbStockLevelEntity;
import com.tuandev.wb_agent_be.domain.entity.WbStockSnapshotItemEntity;
import com.tuandev.wb_agent_be.domain.entity.WbSyncLogEntity;
import com.tuandev.wb_agent_be.domain.entity.WbSyncStateEntity;
import com.tuandev.wb_agent_be.domain.entity.WbUserEntity;
import com.tuandev.wb_agent_be.domain.entity.WbWarehouseEntity;
import com.tuandev.wb_agent_be.domain.repository.WbCardRepository;
import com.tuandev.wb_agent_be.domain.repository.WbCardSizeRepository;
import com.tuandev.wb_agent_be.domain.repository.WbShopCredentialsRepository;
import com.tuandev.wb_agent_be.domain.repository.WbShopRepository;
import com.tuandev.wb_agent_be.domain.repository.WbStockLevelRepository;
import com.tuandev.wb_agent_be.domain.repository.WbStockSnapshotItemRepository;
import com.tuandev.wb_agent_be.domain.repository.WbSyncLogRepository;
import com.tuandev.wb_agent_be.domain.repository.WbSyncStateRepository;
import com.tuandev.wb_agent_be.domain.repository.WbUserRepository;
import com.tuandev.wb_agent_be.domain.repository.WbWarehouseRepository;
import com.tuandev.wb_agent_be.integration.wb.client.WbApiClient;
import com.tuandev.wb_agent_be.integration.wb.dto.WbStockRequest;
import com.tuandev.wb_agent_be.integration.wb.dto.WbStockResponse;
import com.tuandev.wb_agent_be.integration.wb.dto.WbWarehouseDto;
import com.tuandev.wb_agent_be.service.CardsSyncService;
import com.tuandev.wb_agent_be.service.ShopService;
import com.tuandev.wb_agent_be.service.StocksSyncService;
import com.tuandev.wb_agent_be.service.WbCredentialsCryptoService;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;

import javax.sql.DataSource;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:postgresql://localhost:5432/wb_agent",
        "spring.datasource.username=wb_user",
        "spring.datasource.password=wb_password",
        "spring.datasource.driver-class-name=org.postgresql.Driver",
        "spring.jpa.hibernate.ddl-auto=none",
        "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.PostgreSQLDialect",
        "spring.jpa.properties.hibernate.default_schema=live_stock_verification",
        "spring.flyway.enabled=true",
        "spring.flyway.default-schema=live_stock_verification",
        "spring.flyway.schemas=live_stock_verification",
        "spring.flyway.create-schemas=true",
        "wb.api.base-url=https://content-api.wildberries.ru",
        "wb.api.marketplace-base-url=https://marketplace-api.wildberries.ru",
        "wb.api.timeout=30s"
})
class LiveStocksSyncVerificationTest {

    private static final Logger log = LoggerFactory.getLogger(LiveStocksSyncVerificationTest.class);
    private static final String LIVE_SCHEMA = "live_stock_verification";

    @Autowired
    private DataSource dataSource;

    @Autowired
    private WbUserRepository userRepository;

    @Autowired
    private WbShopRepository shopRepository;

    @Autowired
    private WbShopCredentialsRepository credentialsRepository;

    @Autowired
    private ShopService shopService;

    @Autowired
    private CardsSyncService cardsSyncService;

    @Autowired
    private StocksSyncService stocksSyncService;

    @Autowired
    private WbApiClient wbApiClient;

    @Autowired
    private WbCredentialsCryptoService cryptoService;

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
    private WbSyncLogRepository syncLogRepository;

    @Autowired
    private WbSyncStateRepository syncStateRepository;

    @Test
    void verifyLiveWildberriesInventorySyncAndResponseShape() {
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

        WbUserEntity user = userRepository.save(WbUserEntity.builder()
                .email("live-stock-proof-" + UUID.randomUUID() + "@test.com")
                .passwordHash("hash")
                .role(UserRole.ROLE_SELLER)
                .status(UserStatus.ACTIVE)
                .build());

        Long shopId = null;
        try {
            ShopRequest request = new ShopRequest();
            request.setName("Live Stock Verification Shop " + UUID.randomUUID());
            request.setWbApiKey(token);
            shopId = shopService.createShop(user.getUserId(), request).getShopId();

            cardsSyncService.syncCards(user.getUserId(), shopId, 10, true);

            List<WbCardSizeEntity> sizes = cardSizeRepository.findAllByCard_Shop_ShopIdOrderByChrtIdAsc(shopId).stream()
                    .limit(5)
                    .toList();
            assertFalse(sizes.isEmpty(), "Expected synced card sizes before stock verification");

            WbShopCredentialsEntity credentials = credentialsRepository.findById(shopId).orElseThrow();
            String apiKey = cryptoService.decrypt(credentials.getWbApiKeyEncrypted());

            List<WbWarehouseDto> warehouses = wbApiClient.getWarehouses(apiKey).block();
            assertNotNull(warehouses);
            assertFalse(warehouses.isEmpty(), "Expected at least one WB warehouse for live stock verification");

            Long warehouseId = warehouses.getFirst().id();
            List<Long> requestedChrtIds = sizes.stream().map(WbCardSizeEntity::getChrtId).toList();
            WbStockResponse realResponse = wbApiClient.getStocks(apiKey, warehouseId, new WbStockRequest(requestedChrtIds)).block();
            int responseStocksCount = realResponse == null || realResponse.getStocks() == null ? 0 : realResponse.getStocks().size();

            stocksSyncService.syncStocks(user.getUserId(), shopId, requestedChrtIds.size(), 1);

            List<WbWarehouseEntity> firstWarehouses = warehouseRepository.findAllByShop_ShopIdOrderByWbWarehouseIdAsc(shopId);
            List<WbStockLevelEntity> firstLevels = stockLevelRepository.findAllByShop_ShopIdOrderByWarehouse_WbWarehouseIdAscCardSize_ChrtIdAsc(shopId);
            List<WbStockSnapshotItemEntity> firstSnapshots = stockSnapshotItemRepository.findAllByShop_ShopIdOrderByWarehouse_WbWarehouseIdAscChrtIdAsc(shopId);
            Set<Long> firstLevelIds = firstLevels.stream().map(WbStockLevelEntity::getId).collect(Collectors.toSet());
            WbSyncLogEntity firstLog = syncLogRepository.findTopByShop_ShopIdAndSyncNameOrderByStartedAtDesc(shopId, "stocks").orElseThrow();

            stocksSyncService.syncStocks(user.getUserId(), shopId, requestedChrtIds.size(), 1);

            List<WbStockLevelEntity> secondLevels = stockLevelRepository.findAllByShop_ShopIdOrderByWarehouse_WbWarehouseIdAscCardSize_ChrtIdAsc(shopId);
            List<WbStockSnapshotItemEntity> secondSnapshots = stockSnapshotItemRepository.findAllByShop_ShopIdOrderByWarehouse_WbWarehouseIdAscChrtIdAsc(shopId);
            WbSyncLogEntity secondLog = syncLogRepository.findTopByShop_ShopIdAndSyncNameOrderByStartedAtDesc(shopId, "stocks").orElseThrow();
            WbSyncStateEntity state = syncStateRepository.findByShopIdAndSyncName(shopId, "stocks").orElseThrow();

            assertEquals(1, firstWarehouses.size());
            assertEquals(requestedChrtIds.size(), firstLevels.size());
            assertEquals(firstLevels.size(), secondLevels.size());
            assertEquals(firstLevelIds, secondLevels.stream().map(WbStockLevelEntity::getId).collect(Collectors.toSet()));
            assertEquals(requestedChrtIds.size() * 2L, secondSnapshots.size());
            assertEquals(secondLevels.size(),
                    secondLevels.stream()
                            .map(level -> level.getWarehouse().getId() + ":" + level.getCardSize().getId())
                            .collect(Collectors.toSet())
                            .size());
            assertEquals(SyncStatus.COMPLETED, firstLog.getStatus());
            assertEquals(SyncStatus.COMPLETED, secondLog.getStatus());
            assertEquals(SyncStatus.COMPLETED, state.getStatus());
            assertNotNull(state.getLastSuccessfulSyncAt());

            log.info("LIVE_STOCK_DISCOVERY requestedChrtIds={} warehouses={} firstWarehouseId={} responseStocks={}",
                    requestedChrtIds.size(), warehouses.size(), warehouseId, responseStocksCount);
            log.info("LIVE_STOCK_SYNC_EVIDENCE firstRun warehousesPersisted={} stockLevels={} snapshots={} processed={} status={}",
                    firstWarehouses.size(), firstLevels.size(), firstSnapshots.size(), firstLog.getRecordsProcessed(), firstLog.getStatus());
            log.info("LIVE_STOCK_SYNC_EVIDENCE secondRun stockLevels={} snapshots={} processed={} status={}",
                    secondLevels.size(), secondSnapshots.size(), secondLog.getRecordsProcessed(), secondLog.getStatus());
            log.info("LIVE_STOCK_SYNC_STATE lastSuccess={} status={}",
                    state.getLastSuccessfulSyncAt(), state.getStatus());
        } finally {
            if (shopId != null) {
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
}
