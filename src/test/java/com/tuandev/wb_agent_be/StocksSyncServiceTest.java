package com.tuandev.wb_agent_be;

import com.tuandev.wb_agent_be.domain.entity.WbCardEntity;
import com.tuandev.wb_agent_be.domain.entity.WbCardSizeEntity;
import com.tuandev.wb_agent_be.domain.entity.WbShopCredentialsEntity;
import com.tuandev.wb_agent_be.domain.entity.WbShopEntity;
import com.tuandev.wb_agent_be.domain.entity.WbWarehouseEntity;
import com.tuandev.wb_agent_be.domain.repository.WbShopCredentialsRepository;
import com.tuandev.wb_agent_be.integration.wb.client.WbApiClient;
import com.tuandev.wb_agent_be.integration.wb.dto.WbStockDto;
import com.tuandev.wb_agent_be.integration.wb.dto.WbStockRequest;
import com.tuandev.wb_agent_be.integration.wb.dto.WbStockResponse;
import com.tuandev.wb_agent_be.integration.wb.dto.WbWarehouseDto;
import com.tuandev.wb_agent_be.service.ShopService;
import com.tuandev.wb_agent_be.service.ShopSyncLockService;
import com.tuandev.wb_agent_be.service.StocksSyncPersistenceService;
import com.tuandev.wb_agent_be.service.StocksSyncService;
import com.tuandev.wb_agent_be.service.WbCredentialsCryptoService;
import com.tuandev.wb_agent_be.service.WbShopRateLimiterService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class StocksSyncServiceTest {

    @Mock
    private WbApiClient wbApiClient;

    @Mock
    private ShopService shopService;

    @Mock
    private WbShopCredentialsRepository credentialsRepository;

    @Mock
    private WbCredentialsCryptoService credentialsCryptoService;

    @Mock
    private StocksSyncPersistenceService persistenceService;

    @Mock
    private ShopSyncLockService syncLockService;

    @Mock
    private WbShopRateLimiterService rateLimiterService;

    @InjectMocks
    private StocksSyncService stocksSyncService;

    private static final Long USER_ID = 99L;
    private static final Long SHOP_ID = 1L;
    private static final Long WAREHOUSE_ID = 700L;

    private WbShopEntity mockShop;
    private WbShopCredentialsEntity mockCreds;
    private WbWarehouseEntity warehouseEntity;
    private WbCardSizeEntity sizeEntity;

    @BeforeEach
    void setup() {
        mockShop = new WbShopEntity();
        mockShop.setShopId(SHOP_ID);

        mockCreds = new WbShopCredentialsEntity();
        mockCreds.setWbApiKeyEncrypted("encrypted");

        WbCardEntity card = new WbCardEntity();
        card.setId(10L);
        card.setNmId(2001L);

        sizeEntity = new WbCardSizeEntity();
        sizeEntity.setId(20L);
        sizeEntity.setCard(card);
        sizeEntity.setChrtId(5001L);

        warehouseEntity = new WbWarehouseEntity();
        warehouseEntity.setId(30L);
        warehouseEntity.setWbWarehouseId(WAREHOUSE_ID);

        lenient().when(shopService.getOwnedShopOrThrow(USER_ID, SHOP_ID)).thenReturn(mockShop);
        lenient().when(credentialsRepository.findById(SHOP_ID)).thenReturn(Optional.of(mockCreds));
        lenient().when(credentialsCryptoService.decrypt("encrypted")).thenReturn("test-api-key");
        lenient().when(syncLockService.acquireStocksSyncLock(SHOP_ID)).thenReturn(Optional.of("lock-token"));
        lenient().when(persistenceService.startSync(eq(SHOP_ID), any()))
                .thenReturn(new StocksSyncPersistenceService.SyncRunContext(10L));
        lenient().when(persistenceService.loadShopSizes(SHOP_ID, null)).thenReturn(List.of(sizeEntity));
        lenient().when(persistenceService.upsertWarehouses(eq(SHOP_ID), anyList(), any())).thenReturn(List.of(warehouseEntity));
        lenient().when(persistenceService.toRequestedSizeMap(anyList())).thenReturn(java.util.Map.of(5001L, sizeEntity));
        lenient().when(persistenceService.persistWarehouseStocks(eq(10L), eq(SHOP_ID), eq(warehouseEntity), any(), anyList(), any()))
                .thenReturn(1);
    }

    @Test
    void syncStocks_successfulSync_persistsAndCompletes() {
        WbStockDto stockDto = new WbStockDto();
        stockDto.setChrtId(5001L);
        stockDto.setAmount(7);
        WbStockResponse response = new WbStockResponse();
        response.setStocks(List.of(stockDto));

        when(wbApiClient.getWarehouses("test-api-key"))
                .thenReturn(Mono.just(List.of(new WbWarehouseDto(WAREHOUSE_ID, "Main Warehouse", 15, 1, 1, false, false))));
        when(wbApiClient.getStocks(eq("test-api-key"), eq(WAREHOUSE_ID), any(WbStockRequest.class)))
                .thenReturn(Mono.just(response));

        stocksSyncService.syncStocks(USER_ID, SHOP_ID, null, null);

        verify(rateLimiterService).acquireWarehousesPermit(SHOP_ID);
        verify(rateLimiterService).acquireStocksPermit(SHOP_ID);
        verify(persistenceService).persistWarehouseStocks(eq(10L), eq(SHOP_ID), eq(warehouseEntity), any(), anyList(), any());
        verify(persistenceService).completeSync(eq(10L), eq(SHOP_ID), eq(1), any(), eq(true));
        verify(syncLockService).releaseStocksSyncLock(SHOP_ID, "lock-token");
    }

    @Test
    void syncStocks_rejectsConcurrentSyncAttempt() {
        when(syncLockService.acquireStocksSyncLock(SHOP_ID)).thenReturn(Optional.empty());

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> stocksSyncService.syncStocks(USER_ID, SHOP_ID, null, null)
        );

        assertEquals(409, exception.getStatusCode().value());
        verifyNoInteractions(rateLimiterService, wbApiClient, persistenceService);
    }

    @Test
    void syncStocks_validatesLimits() {
        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> stocksSyncService.syncStocks(USER_ID, SHOP_ID, 0, null)
        );

        assertEquals(400, exception.getStatusCode().value());
    }
}
