package com.tuandev.wb_agent_be.service;

import com.tuandev.wb_agent_be.domain.entity.WbShopCredentialsEntity;
import com.tuandev.wb_agent_be.domain.entity.WbShopEntity;
import com.tuandev.wb_agent_be.domain.repository.WbShopCredentialsRepository;
import com.tuandev.wb_agent_be.integration.wb.client.WbApiClient;
import com.tuandev.wb_agent_be.integration.wb.dto.WbCardListRequest;
import com.tuandev.wb_agent_be.integration.wb.dto.WbCardListResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.OffsetDateTime;

@Service
@RequiredArgsConstructor
@Slf4j
public class CardsSyncService {

    private final WbApiClient wbApiClient;
    private final ShopService shopService;
    private final WbShopCredentialsRepository credentialsRepository;
    private final WbCredentialsCryptoService credentialsCryptoService;
    private final CardsSyncPersistenceService persistenceService;
    private final ShopSyncLockService syncLockService;
    private final WbShopRateLimiterService rateLimiterService;

    public void syncCards(Long userId, Long shopId, int limit, boolean onePageOnly) {
        shopService.getOwnedShopOrThrow(userId, shopId);
        syncCardsForShop(shopId, limit, onePageOnly);
    }

    public void syncCardsForShop(Long shopId, int limit, boolean onePageOnly) {
        if (limit <= 0 || limit > 1000) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Limit must be between 1 and 1000");
        }

        WbShopEntity shop = shopService.getShopOrThrow(shopId);
        WbShopCredentialsEntity credentials = credentialsRepository.findById(shopId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Shop credentials not found"));

        String lockToken = syncLockService.acquireCardsSyncLock(shopId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "Cards sync already in progress"));

        OffsetDateTime runStartedAt = OffsetDateTime.now();
        CardsSyncPersistenceService.SyncRunContext syncContext = persistenceService.startSync(shopId, runStartedAt);

        String cursorUpdatedAt = syncContext.cursorUpdatedAt() != null ? syncContext.cursorUpdatedAt().toString() : null;
        Long cursorNmId = syncContext.cursorNmId();
        int totalProcessed = 0;
        String apiKey = credentialsCryptoService.decrypt(credentials.getWbApiKeyEncrypted());

        try {
            boolean hasMore = true;
            while (hasMore) {
                rateLimiterService.acquireCardsPermit(shopId);

                WbCardListResponse response = wbApiClient.getCardsList(apiKey, buildRequest(limit, cursorUpdatedAt, cursorNmId))
                        .block();

                if (response == null || response.getCards() == null || response.getCards().isEmpty()) {
                    break;
                }

                CardsSyncPersistenceService.PagePersistResult pageResult = persistenceService.persistPage(
                        shopId,
                        response.getCards(),
                        response.getCursor(),
                        OffsetDateTime.now()
                );
                totalProcessed += pageResult.recordsProcessed();
                cursorUpdatedAt = pageResult.cursorUpdatedAt() != null ? pageResult.cursorUpdatedAt().toString() : null;
                cursorNmId = pageResult.cursorNmId();

                hasMore = !onePageOnly && hasMorePages(response, limit);
            }

            persistenceService.completeSync(syncContext.syncLogId(), shopId, totalProcessed, runStartedAt, !onePageOnly);
        } catch (Exception ex) {
            persistenceService.failSync(syncContext.syncLogId(), shopId, totalProcessed, sanitizeError(ex));
            log.error("Error during WB cards sync for shop {}", shopId, ex);
            throw ex;
        } finally {
            syncLockService.releaseCardsSyncLock(shopId, lockToken);
        }
    }

    private boolean hasMorePages(WbCardListResponse response, int limit) {
        return response.getCursor() != null && response.getCursor().getTotal() != null
                && response.getCursor().getTotal() >= limit;
    }

    private WbCardListRequest buildRequest(int limit, String updatedAt, Long nmId) {
        WbCardListRequest.Cursor cursor = WbCardListRequest.Cursor.builder()
                .limit(limit)
                .updatedAt(updatedAt)
                .nmID(nmId)
                .build();

        return WbCardListRequest.builder()
                .settings(WbCardListRequest.Settings.builder()
                        .sort(WbCardListRequest.Sort.builder().ascending(true).build())
                        .cursor(cursor)
                        .filter(WbCardListRequest.Filter.builder().withPhoto(-1).build())
                        .build())
                .build();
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
