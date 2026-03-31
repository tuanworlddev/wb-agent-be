package com.tuandev.wb_agent_be;

import com.tuandev.wb_agent_be.domain.entity.ShopStatus;
import com.tuandev.wb_agent_be.domain.entity.SyncStatus;
import com.tuandev.wb_agent_be.domain.entity.UserRole;
import com.tuandev.wb_agent_be.domain.entity.UserStatus;
import com.tuandev.wb_agent_be.domain.entity.WbCardEntity;
import com.tuandev.wb_agent_be.domain.entity.WbCardSizeEntity;
import com.tuandev.wb_agent_be.domain.entity.WbShopCredentialsEntity;
import com.tuandev.wb_agent_be.domain.entity.WbShopEntity;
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
import com.tuandev.wb_agent_be.integration.wb.dto.WbStockDto;
import com.tuandev.wb_agent_be.integration.wb.dto.WbStockResponse;
import com.tuandev.wb_agent_be.integration.wb.dto.WbWarehouseDto;
import com.tuandev.wb_agent_be.service.StocksSyncService;
import com.tuandev.wb_agent_be.service.WbCredentialsCryptoService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.when;

@SpringBootTest
class StocksSyncProofIntegrationTest {

    @Autowired
    private StocksSyncService stocksSyncService;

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
    private WbSyncStateRepository syncStateRepository;

    @Autowired
    private WbSyncLogRepository syncLogRepository;

    @Autowired
    private WbCredentialsCryptoService cryptoService;

    @MockitoBean
    private WbApiClient wbApiClient;

    @MockitoBean
    private com.tuandev.wb_agent_be.service.ShopSyncLockService syncLockService;

    @MockitoBean
    private com.tuandev.wb_agent_be.service.WbShopRateLimiterService rateLimiterService;

    private Long userId;
    private Long shopId;

    @BeforeEach
    void setUp() {
        reset(wbApiClient, syncLockService, rateLimiterService);
        doNothing().when(rateLimiterService).acquireWarehousesPermit(any());
        doNothing().when(rateLimiterService).acquireStocksPermit(any());
        when(syncLockService.acquireStocksSyncLock(any())).thenReturn(Optional.of(UUID.randomUUID().toString()));
        doNothing().when(syncLockService).releaseStocksSyncLock(any(), any());

        WbUserEntity user = userRepository.save(WbUserEntity.builder()
                .email("stock-proof-" + UUID.randomUUID() + "@test.com")
                .passwordHash("hash")
                .role(UserRole.ROLE_SELLER)
                .status(UserStatus.ACTIVE)
                .build());
        userId = user.getUserId();

        WbShopEntity shop = shopRepository.save(WbShopEntity.builder()
                .user(user)
                .name("Stock Proof Shop " + UUID.randomUUID())
                .status(ShopStatus.ACTIVE)
                .build());
        shopId = shop.getShopId();

        credentialsRepository.save(WbShopCredentialsEntity.builder()
                .shop(shop)
                .wbApiKeyEncrypted(cryptoService.encrypt("proof-token"))
                .wbApiKeyMasked(cryptoService.mask("proof-token"))
                .build());

        cardRepository.save(createCard(shop, 1001L, 5001L));
    }

    @AfterEach
    void tearDown() {
        stockSnapshotItemRepository.deleteAll();
        stockLevelRepository.deleteAll();
        warehouseRepository.deleteAll();
        cardSizeRepository.deleteAll();
        cardRepository.deleteAll();
        syncLogRepository.deleteAll();
        syncStateRepository.deleteAll();
        credentialsRepository.deleteAll();
        shopRepository.deleteAll();
        userRepository.deleteAll();
    }

    @Test
    void syncTwice_updatesCurrentRowsWithoutDuplicates() {
        when(wbApiClient.getWarehouses("proof-token"))
                .thenReturn(Mono.just(List.of(new WbWarehouseDto(15L, "Main", 1, 1, 1, false, false))))
                .thenReturn(Mono.just(List.of(new WbWarehouseDto(15L, "Main", 1, 1, 1, false, false))));
        when(wbApiClient.getStocks(eq("proof-token"), eq(15L), any()))
                .thenReturn(Mono.just(stockResponse(stock(5001L, 5))))
                .thenReturn(Mono.just(stockResponse(stock(5001L, 9))));

        stocksSyncService.syncStocks(userId, shopId, null, null);

        WbStockLevelEntity firstLevel = stockLevelRepository.findAllByShop_ShopIdOrderByWarehouse_WbWarehouseIdAscCardSize_ChrtIdAsc(shopId).getFirst();
        Long firstLevelId = firstLevel.getId();

        stocksSyncService.syncStocks(userId, shopId, null, null);

        List<WbStockLevelEntity> levels = stockLevelRepository.findAllByShop_ShopIdOrderByWarehouse_WbWarehouseIdAscCardSize_ChrtIdAsc(shopId);
        List<WbStockSnapshotItemEntity> snapshotItems = stockSnapshotItemRepository.findAllByShop_ShopIdOrderByWarehouse_WbWarehouseIdAscChrtIdAsc(shopId);

        assertEquals(1, levels.size());
        assertEquals(firstLevelId, levels.getFirst().getId());
        assertEquals(9, levels.getFirst().getAmount());
        assertEquals(2, snapshotItems.size());
        assertEquals(1, warehouseRepository.countByShop_ShopId(shopId));
        assertEquals(SyncStatus.COMPLETED,
                syncLogRepository.findTopByShop_ShopIdAndSyncNameOrderByStartedAtDesc(shopId, "stocks").orElseThrow().getStatus());
    }

    @Test
    void missingStocksAreRecordedAsZeroInAuthoritativeSync() {
        when(wbApiClient.getWarehouses("proof-token"))
                .thenReturn(Mono.just(List.of(new WbWarehouseDto(15L, "Main", 1, 1, 1, false, false))))
                .thenReturn(Mono.just(List.of(new WbWarehouseDto(15L, "Main", 1, 1, 1, false, false))));
        when(wbApiClient.getStocks(eq("proof-token"), eq(15L), any()))
                .thenReturn(Mono.just(stockResponse(stock(5001L, 4))))
                .thenReturn(Mono.just(stockResponse()));

        stocksSyncService.syncStocks(userId, shopId, null, null);
        stocksSyncService.syncStocks(userId, shopId, null, null);

        WbStockLevelEntity level = stockLevelRepository.findAllByShop_ShopIdOrderByWarehouse_WbWarehouseIdAscCardSize_ChrtIdAsc(shopId).getFirst();
        assertEquals(0, level.getAmount());
    }

    @Test
    void failedSync_marksStateFailedAndKeepsPreviousCurrentStock() {
        when(wbApiClient.getWarehouses("proof-token"))
                .thenReturn(Mono.just(List.of(new WbWarehouseDto(15L, "Main", 1, 1, 1, false, false))))
                .thenReturn(Mono.just(List.of(new WbWarehouseDto(15L, "Main", 1, 1, 1, false, false))));
        when(wbApiClient.getStocks(eq("proof-token"), eq(15L), any()))
                .thenReturn(Mono.just(stockResponse(stock(5001L, 3))))
                .thenThrow(new IllegalStateException("inventory downstream failed"));

        stocksSyncService.syncStocks(userId, shopId, null, null);

        assertThrows(IllegalStateException.class, () -> stocksSyncService.syncStocks(userId, shopId, null, null));

        WbStockLevelEntity level = stockLevelRepository.findAllByShop_ShopIdOrderByWarehouse_WbWarehouseIdAscCardSize_ChrtIdAsc(shopId).getFirst();
        WbSyncStateEntity state = syncStateRepository.findByShopIdAndSyncName(shopId, "stocks").orElseThrow();
        WbSyncLogEntity log = syncLogRepository.findTopByShop_ShopIdAndSyncNameOrderByStartedAtDesc(shopId, "stocks").orElseThrow();

        assertEquals(3, level.getAmount());
        assertEquals(SyncStatus.FAILED, state.getStatus());
        assertEquals(SyncStatus.FAILED, log.getStatus());
        assertTrue(log.getErrorMessage().contains("inventory downstream failed"));
    }

    private WbCardEntity createCard(WbShopEntity shop, Long nmId, Long chrtId) {
        WbCardEntity card = new WbCardEntity();
        card.setShop(shop);
        card.setNmId(nmId);
        card.setImtId(nmId + 1000);
        card.setTitle("Card " + nmId);
        card.setIsActive(true);

        WbCardSizeEntity size = new WbCardSizeEntity();
        size.setChrtId(chrtId);
        size.setTechSize("M");
        size.setWbSize("46");
        size.setSkus(List.of("sku-" + chrtId));
        card.addSize(size);
        return card;
    }

    private WbStockDto stock(Long chrtId, Integer amount) {
        WbStockDto stock = new WbStockDto();
        stock.setChrtId(chrtId);
        stock.setAmount(amount);
        return stock;
    }

    private WbStockResponse stockResponse(WbStockDto... stocks) {
        WbStockResponse response = new WbStockResponse();
        response.setStocks(List.of(stocks));
        return response;
    }
}
