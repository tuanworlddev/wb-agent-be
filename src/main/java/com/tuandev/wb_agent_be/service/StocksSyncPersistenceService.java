package com.tuandev.wb_agent_be.service;

import com.tuandev.wb_agent_be.domain.entity.SyncStatus;
import com.tuandev.wb_agent_be.domain.entity.SyncType;
import com.tuandev.wb_agent_be.domain.entity.WbCardSizeEntity;
import com.tuandev.wb_agent_be.domain.entity.WbShopEntity;
import com.tuandev.wb_agent_be.domain.entity.WbStockLevelEntity;
import com.tuandev.wb_agent_be.domain.entity.WbStockSnapshotItemEntity;
import com.tuandev.wb_agent_be.domain.entity.WbSyncLogEntity;
import com.tuandev.wb_agent_be.domain.entity.WbSyncStateEntity;
import com.tuandev.wb_agent_be.domain.entity.WbWarehouseEntity;
import com.tuandev.wb_agent_be.domain.repository.WbCardSizeRepository;
import com.tuandev.wb_agent_be.domain.repository.WbShopRepository;
import com.tuandev.wb_agent_be.domain.repository.WbStockLevelRepository;
import com.tuandev.wb_agent_be.domain.repository.WbStockSnapshotItemRepository;
import com.tuandev.wb_agent_be.domain.repository.WbSyncLogRepository;
import com.tuandev.wb_agent_be.domain.repository.WbSyncStateRepository;
import com.tuandev.wb_agent_be.domain.repository.WbWarehouseRepository;
import com.tuandev.wb_agent_be.integration.wb.dto.WbStockDto;
import com.tuandev.wb_agent_be.integration.wb.dto.WbWarehouseDto;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class StocksSyncPersistenceService {

    private static final String SYNC_NAME = "stocks";

    private final WbCardSizeRepository cardSizeRepository;
    private final WbWarehouseRepository warehouseRepository;
    private final WbStockLevelRepository stockLevelRepository;
    private final WbStockSnapshotItemRepository stockSnapshotItemRepository;
    private final WbSyncStateRepository syncStateRepository;
    private final WbSyncLogRepository syncLogRepository;
    private final WbShopRepository shopRepository;
    private final ShopSyncStateService syncStateService;

    @Transactional
    public SyncRunContext startSync(Long shopId, OffsetDateTime startedAt) {
        WbShopEntity shopRef = shopRepository.getReferenceById(shopId);

        WbSyncLogEntity syncLog = new WbSyncLogEntity();
        syncLog.setShop(shopRef);
        syncLog.setSyncName(SYNC_NAME);
        syncLog.setStartedAt(startedAt);
        syncLog.setStatus(SyncStatus.IN_PROGRESS);
        syncLog.setRecordsProcessed(0);
        syncLog = syncLogRepository.save(syncLog);

        syncStateService.markStarted(shopId, SyncType.STOCKS, startedAt);

        return new SyncRunContext(syncLog.getId());
    }

    @Transactional(readOnly = true)
    public List<WbCardSizeEntity> loadShopSizes(Long shopId, Integer sizeLimit) {
        List<WbCardSizeEntity> sizes = cardSizeRepository.findAllByCard_Shop_ShopIdOrderByChrtIdAsc(shopId).stream()
                .filter(size -> size.getChrtId() != null)
                .toList();
        sizes.forEach(size -> {
            size.getCard().getId();
            size.getCard().getNmId();
        });
        if (sizeLimit == null || sizeLimit >= sizes.size()) {
            return sizes;
        }
        return new ArrayList<>(sizes.subList(0, sizeLimit));
    }

    @Transactional
    public List<WbWarehouseEntity> upsertWarehouses(Long shopId, List<WbWarehouseDto> warehouseDtos, OffsetDateTime seenAt) {
        WbShopEntity shopRef = shopRepository.getReferenceById(shopId);
        Map<Long, WbWarehouseEntity> existingByExternalId = warehouseRepository.findAllByShop_ShopIdAndWbWarehouseIdIn(
                        shopId,
                        warehouseDtos.stream().map(WbWarehouseDto::id).filter(Objects::nonNull).toList()
                ).stream()
                .collect(Collectors.toMap(WbWarehouseEntity::getWbWarehouseId, warehouse -> warehouse));

        List<WbWarehouseEntity> warehouses = new ArrayList<>();
        for (WbWarehouseDto warehouseDto : warehouseDtos) {
            WbWarehouseEntity warehouse = existingByExternalId.get(warehouseDto.id());
            if (warehouse == null) {
                warehouse = new WbWarehouseEntity();
                warehouse.setShop(shopRef);
                warehouse.setWbWarehouseId(warehouseDto.id());
            }
            warehouse.setName(warehouseDto.name());
            warehouse.setOfficeId(warehouseDto.officeId());
            warehouse.setCargoType(warehouseDto.cargoType());
            warehouse.setDeliveryType(warehouseDto.deliveryType());
            warehouse.setIsDeleting(Boolean.TRUE.equals(warehouseDto.isDeleting()));
            warehouse.setIsProcessing(Boolean.TRUE.equals(warehouseDto.isProcessing()));
            warehouse.setIsActive(true);
            warehouse.setSyncedAt(seenAt);
            warehouses.add(warehouseRepository.save(warehouse));
        }
        return warehouses;
    }

    @Transactional
    public int persistWarehouseStocks(Long syncLogId,
                                      Long shopId,
                                      WbWarehouseEntity warehouse,
                                      Map<Long, WbCardSizeEntity> requestedSizesByChrtId,
                                      List<WbStockDto> stockDtos,
                                      OffsetDateTime seenAt) {
        if (requestedSizesByChrtId.isEmpty()) {
            return 0;
        }

        WbShopEntity shopRef = shopRepository.getReferenceById(shopId);
        WbSyncLogEntity syncLogRef = syncLogRepository.getReferenceById(syncLogId);

        Map<Long, Integer> amountsByChrtId = new HashMap<>();
        if (stockDtos != null) {
            for (WbStockDto stockDto : stockDtos) {
                if (stockDto.getChrtId() != null) {
                    amountsByChrtId.put(stockDto.getChrtId(), normalizeAmount(stockDto.getAmount()));
                }
            }
        }

        for (Map.Entry<Long, WbCardSizeEntity> entry : requestedSizesByChrtId.entrySet()) {
            WbCardSizeEntity size = entry.getValue();
            Integer amount = amountsByChrtId.getOrDefault(entry.getKey(), 0);

            WbStockLevelEntity level = stockLevelRepository
                    .findByShop_ShopIdAndWarehouse_IdAndCardSize_Id(shopId, warehouse.getId(), size.getId())
                    .orElseGet(() -> {
                        WbStockLevelEntity newLevel = new WbStockLevelEntity();
                        newLevel.setShop(shopRef);
                        newLevel.setWarehouse(warehouse);
                        newLevel.setCard(size.getCard());
                        newLevel.setCardSize(size);
                        newLevel.setChrtId(size.getChrtId());
                        return newLevel;
                    });
            level.setAmount(amount);
            level.setSyncedAt(seenAt);
            stockLevelRepository.save(level);

            WbStockSnapshotItemEntity snapshotItem = new WbStockSnapshotItemEntity();
            snapshotItem.setSyncLog(syncLogRef);
            snapshotItem.setShop(shopRef);
            snapshotItem.setWarehouse(warehouse);
            snapshotItem.setCardId(size.getCard().getId());
            snapshotItem.setCardSizeId(size.getId());
            snapshotItem.setNmId(size.getCard().getNmId());
            snapshotItem.setChrtId(size.getChrtId());
            snapshotItem.setAmount(amount);
            snapshotItem.setCapturedAt(seenAt);
            stockSnapshotItemRepository.save(snapshotItem);
        }

        return requestedSizesByChrtId.size();
    }

    @Transactional
    public void completeSync(Long syncLogId,
                             Long shopId,
                             int recordsProcessed,
                             OffsetDateTime runStartedAt,
                             boolean authoritative) {
        OffsetDateTime completedAt = OffsetDateTime.now();

        syncStateService.markCompleted(shopId, SyncType.STOCKS, completedAt);

        if (authoritative) {
            warehouseRepository.markInactiveForShopBefore(shopId, runStartedAt);
            stockLevelRepository.zeroMissingForShopBefore(shopId, runStartedAt, completedAt);
        }

        WbSyncLogEntity syncLog = syncLogRepository.findById(syncLogId)
                .orElseThrow(() -> new IllegalStateException("Sync log not found"));
        syncLog.setRecordsProcessed(recordsProcessed);
        syncLog.setFinishedAt(completedAt);
        syncLog.setStatus(SyncStatus.COMPLETED);
        syncLogRepository.save(syncLog);
    }

    @Transactional
    public void failSync(Long syncLogId, Long shopId, int recordsProcessed, String errorMessage) {
        syncStateService.markFailed(shopId, SyncType.STOCKS, OffsetDateTime.now());

        syncLogRepository.findById(syncLogId).ifPresent(syncLog -> {
            syncLog.setRecordsProcessed(recordsProcessed);
            syncLog.setFinishedAt(OffsetDateTime.now());
            syncLog.setStatus(SyncStatus.FAILED);
            syncLog.setErrorMessage(errorMessage);
            syncLogRepository.save(syncLog);
        });
    }

    public Map<Long, WbCardSizeEntity> toRequestedSizeMap(List<WbCardSizeEntity> sizes) {
        Map<Long, WbCardSizeEntity> requested = new LinkedHashMap<>();
        for (WbCardSizeEntity size : sizes) {
            requested.put(size.getChrtId(), size);
        }
        return requested;
    }

    private int normalizeAmount(Integer amount) {
        return amount == null ? 0 : Math.max(amount, 0);
    }

    public record SyncRunContext(Long syncLogId) {
    }
}
