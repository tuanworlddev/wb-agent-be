package com.tuandev.wb_agent_be.service;

import com.tuandev.wb_agent_be.domain.entity.WbCardSizeEntity;
import com.tuandev.wb_agent_be.domain.entity.WbShopCredentialsEntity;
import com.tuandev.wb_agent_be.domain.entity.WbShopEntity;
import com.tuandev.wb_agent_be.domain.entity.WbWarehouseEntity;
import com.tuandev.wb_agent_be.domain.repository.WbShopCredentialsRepository;
import com.tuandev.wb_agent_be.integration.wb.client.WbApiClient;
import com.tuandev.wb_agent_be.integration.wb.dto.WbStockRequest;
import com.tuandev.wb_agent_be.integration.wb.dto.WbStockResponse;
import com.tuandev.wb_agent_be.integration.wb.dto.WbWarehouseDto;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
@Slf4j
public class StocksSyncService {

    private static final int MAX_WB_STOCK_BATCH = 1000;

    private final WbApiClient wbApiClient;
    private final ShopService shopService;
    private final WbShopCredentialsRepository credentialsRepository;
    private final WbCredentialsCryptoService credentialsCryptoService;
    private final StocksSyncPersistenceService persistenceService;
    private final ShopSyncLockService syncLockService;
    private final WbShopRateLimiterService rateLimiterService;

    public void syncStocks(Long userId, Long shopId, Integer sizeLimit, Integer warehouseLimit) {
        shopService.getOwnedShopOrThrow(userId, shopId);
        syncStocksForShop(shopId, sizeLimit, warehouseLimit);
    }

    public void syncStocksForShop(Long shopId, Integer sizeLimit, Integer warehouseLimit) {
        validateLimit("sizeLimit", sizeLimit, 100_000);
        validateLimit("warehouseLimit", warehouseLimit, 1_000);

        WbShopEntity shop = shopService.getShopOrThrow(shopId);
        WbShopCredentialsEntity credentials = credentialsRepository.findById(shopId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Shop credentials not found"));

        String lockToken = syncLockService.acquireStocksSyncLock(shopId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "Stocks sync already in progress"));

        OffsetDateTime runStartedAt = OffsetDateTime.now();
        StocksSyncPersistenceService.SyncRunContext syncContext = persistenceService.startSync(shopId, runStartedAt);
        int totalProcessed = 0;
        String apiKey = credentialsCryptoService.decrypt(credentials.getWbApiKeyEncrypted());
        boolean authoritative = sizeLimit == null && warehouseLimit == null;

        try {
            rateLimiterService.acquireWarehousesPermit(shopId);
            List<WbWarehouseDto> warehouseDtos = wbApiClient.getWarehouses(apiKey).block();
            List<WbWarehouseDto> selectedWarehouses = applyWarehouseLimit(warehouseDtos, warehouseLimit);
            List<WbWarehouseEntity> warehouses = persistenceService.upsertWarehouses(
                    shopId,
                    selectedWarehouses,
                    OffsetDateTime.now()
            );

            List<WbCardSizeEntity> sizes = persistenceService.loadShopSizes(shopId, sizeLimit);
            for (WbWarehouseEntity warehouse : warehouses) {
                totalProcessed += syncWarehouseStocks(shopId, syncContext.syncLogId(), apiKey, warehouse, sizes);
            }

            persistenceService.completeSync(syncContext.syncLogId(), shopId, totalProcessed, runStartedAt, authoritative);
        } catch (Exception ex) {
            persistenceService.failSync(syncContext.syncLogId(), shopId, totalProcessed, sanitizeError(ex));
            log.error("Error during WB stocks sync for shop {}", shopId, ex);
            throw ex;
        } finally {
            syncLockService.releaseStocksSyncLock(shopId, lockToken);
        }
    }

    private int syncWarehouseStocks(Long shopId,
                                    Long syncLogId,
                                    String apiKey,
                                    WbWarehouseEntity warehouse,
                                    List<WbCardSizeEntity> sizes) {
        int processed = 0;
        for (List<WbCardSizeEntity> batch : partition(sizes, MAX_WB_STOCK_BATCH)) {
            Map<Long, WbCardSizeEntity> requestedSizesByChrtId = persistenceService.toRequestedSizeMap(batch);
            rateLimiterService.acquireStocksPermit(shopId);
            WbStockResponse response = wbApiClient.getStocks(
                    apiKey,
                    warehouse.getWbWarehouseId(),
                    new WbStockRequest(new ArrayList<>(requestedSizesByChrtId.keySet()))
            ).block();

            processed += persistenceService.persistWarehouseStocks(
                    syncLogId,
                    shopId,
                    warehouse,
                    requestedSizesByChrtId,
                    response != null ? response.getStocks() : List.of(),
                    OffsetDateTime.now()
            );
        }
        return processed;
    }

    private List<WbWarehouseDto> applyWarehouseLimit(List<WbWarehouseDto> warehouseDtos, Integer warehouseLimit) {
        List<WbWarehouseDto> safeWarehouses = warehouseDtos == null ? List.of() : warehouseDtos;
        if (warehouseLimit == null || warehouseLimit >= safeWarehouses.size()) {
            return safeWarehouses;
        }
        return new ArrayList<>(safeWarehouses.subList(0, warehouseLimit));
    }

    private List<List<WbCardSizeEntity>> partition(List<WbCardSizeEntity> sizes, int batchSize) {
        List<List<WbCardSizeEntity>> partitions = new ArrayList<>();
        for (int index = 0; index < sizes.size(); index += batchSize) {
            partitions.add(sizes.subList(index, Math.min(index + batchSize, sizes.size())));
        }
        return partitions;
    }

    private void validateLimit(String name, Integer value, int max) {
        if (value != null && (value <= 0 || value > max)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, name + " must be between 1 and " + max);
        }
    }

    private String sanitizeError(Exception ex) {
        String message = ex.getMessage();
        if (message == null || message.isBlank()) {
            return ex.getClass().getSimpleName();
        }

        String normalized = message.replaceAll("[\\r\\n\\t]+", " ").trim();
        return normalized.length() > 1000 ? normalized.substring(0, 1000) : normalized;
    }
}
