package com.tuandev.wb_agent_be.service;

import com.tuandev.wb_agent_be.domain.entity.SyncStatus;
import com.tuandev.wb_agent_be.domain.entity.SyncType;
import com.tuandev.wb_agent_be.domain.entity.WbCardEntity;
import com.tuandev.wb_agent_be.domain.entity.WbCardSizeEntity;
import com.tuandev.wb_agent_be.domain.entity.WbShopEntity;
import com.tuandev.wb_agent_be.domain.entity.WbSyncLogEntity;
import com.tuandev.wb_agent_be.domain.entity.WbSyncStateEntity;
import com.tuandev.wb_agent_be.domain.repository.WbCardRepository;
import com.tuandev.wb_agent_be.domain.repository.WbShopRepository;
import com.tuandev.wb_agent_be.domain.repository.WbSyncLogRepository;
import com.tuandev.wb_agent_be.domain.repository.WbSyncStateRepository;
import com.tuandev.wb_agent_be.integration.wb.dto.WbCardDto;
import com.tuandev.wb_agent_be.integration.wb.dto.WbCardSizeDto;
import com.tuandev.wb_agent_be.integration.wb.dto.WbCursorDto;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class CardsSyncPersistenceService {

    private static final String SYNC_NAME = "cards";

    private final WbCardRepository cardRepository;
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

        WbSyncStateEntity syncState = syncStateService.markStarted(shopId, SyncType.CARDS, startedAt);

        return new SyncRunContext(syncLog.getId(), syncState.getCursorUpdatedAt(), syncState.getCursorNmId());
    }

    @Transactional
    public PagePersistResult persistPage(Long shopId, List<WbCardDto> cards, WbCursorDto cursor, OffsetDateTime seenAt) {
        WbShopEntity shopRef = shopRepository.getReferenceById(shopId);

        for (WbCardDto cardDto : cards) {
            WbCardEntity entity = cardRepository.findByShop_ShopIdAndNmId(shopId, cardDto.getNmId())
                    .orElseGet(() -> {
                        WbCardEntity newEntity = new WbCardEntity();
                        newEntity.setShop(shopRef);
                        newEntity.setNmId(cardDto.getNmId());
                        return newEntity;
                    });
            mergeCard(entity, cardDto, seenAt);
            cardRepository.save(entity);
        }

        WbSyncStateEntity syncState = syncStateRepository.findByShopIdAndSyncName(shopId, SYNC_NAME)
                .orElseThrow(() -> new IllegalStateException("Sync state not initialized"));
        if (cursor != null) {
            syncState.setCursorUpdatedAt(cursor.getUpdatedAt() != null ? OffsetDateTime.parse(cursor.getUpdatedAt()) : null);
            syncState.setCursorNmId(cursor.getNmId());
        }
        syncState.setStatus(SyncStatus.IN_PROGRESS);
        syncStateRepository.save(syncState);

        return new PagePersistResult(cards.size(), syncState.getCursorUpdatedAt(), syncState.getCursorNmId());
    }

    @Transactional
    public void completeSync(Long syncLogId, Long shopId, int recordsProcessed, OffsetDateTime runStartedAt, boolean fullSync) {
        WbSyncStateEntity syncState = syncStateRepository.findByShopIdAndSyncName(shopId, SYNC_NAME)
                .orElseThrow(() -> new IllegalStateException("Sync state not found"));
        OffsetDateTime completedAt = OffsetDateTime.now();
        syncStateService.markCompleted(shopId, SyncType.CARDS, completedAt);

        if (fullSync) {
            cardRepository.markInactiveForShopBefore(shopId, runStartedAt);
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
        syncStateService.markFailed(shopId, SyncType.CARDS, OffsetDateTime.now());

        syncLogRepository.findById(syncLogId).ifPresent(syncLog -> {
            syncLog.setRecordsProcessed(recordsProcessed);
            syncLog.setFinishedAt(OffsetDateTime.now());
            syncLog.setStatus(SyncStatus.FAILED);
            syncLog.setErrorMessage(errorMessage);
            syncLogRepository.save(syncLog);
        });
    }

    private void mergeCard(WbCardEntity entity, WbCardDto cardDto, OffsetDateTime seenAt) {
        entity.setImtId(cardDto.getImtId());
        entity.setNmUuid(cardDto.getNmUuid());
        entity.setVendorCode(cardDto.getVendorCode());
        entity.setBrand(cardDto.getBrand());
        entity.setTitle(cardDto.getTitle());
        entity.setSubjectId(cardDto.getSubjectID());
        entity.setSubjectName(cardDto.getSubjectName());
        entity.setDescription(cardDto.getDescription());
        entity.setIsActive(true);
        entity.setSyncedAt(seenAt);

        if (cardDto.getDimensions() != null) {
            entity.setDimensionLength(cardDto.getDimensions().getLength());
            entity.setDimensionWidth(cardDto.getDimensions().getWidth());
            entity.setDimensionHeight(cardDto.getDimensions().getHeight());
            entity.setWeightBrutto(cardDto.getDimensions().getWeightBrutto());
            entity.setDimensionIsValid(cardDto.getDimensions().getIsValid());
        } else {
            entity.setDimensionLength(null);
            entity.setDimensionWidth(null);
            entity.setDimensionHeight(null);
            entity.setWeightBrutto(null);
            entity.setDimensionIsValid(null);
        }

        entity.setPhotos(cardDto.getPhotos());
        entity.setCharacteristics(cardDto.getCharacteristics());
        entity.setCreatedAt(cardDto.getCreatedAt() != null ? OffsetDateTime.parse(cardDto.getCreatedAt()) : null);
        entity.setUpdatedAt(cardDto.getUpdatedAt() != null ? OffsetDateTime.parse(cardDto.getUpdatedAt()) : null);

        mergeSizes(entity, cardDto.getSizes());
    }

    private void mergeSizes(WbCardEntity entity, List<WbCardSizeDto> sizeDtos) {
        Map<Long, WbCardSizeEntity> existingByChrtId = new HashMap<>();
        for (WbCardSizeEntity size : entity.getSizes()) {
            existingByChrtId.put(size.getChrtId(), size);
        }

        if (sizeDtos != null) {
            for (WbCardSizeDto sizeDto : sizeDtos) {
                WbCardSizeEntity sizeEntity = existingByChrtId.remove(sizeDto.getChrtId());
                if (sizeEntity == null) {
                    sizeEntity = new WbCardSizeEntity();
                    sizeEntity.setChrtId(sizeDto.getChrtId());
                    entity.addSize(sizeEntity);
                }
                sizeEntity.setTechSize(sizeDto.getTechSize());
                sizeEntity.setWbSize(sizeDto.getWbSize());
                sizeEntity.setSkus(sizeDto.getSkus());
            }
        }

        for (WbCardSizeEntity staleSize : existingByChrtId.values()) {
            entity.removeSize(staleSize);
        }
    }

    public record SyncRunContext(Long syncLogId, OffsetDateTime cursorUpdatedAt, Long cursorNmId) {
    }

    public record PagePersistResult(int recordsProcessed, OffsetDateTime cursorUpdatedAt, Long cursorNmId) {
    }
}
