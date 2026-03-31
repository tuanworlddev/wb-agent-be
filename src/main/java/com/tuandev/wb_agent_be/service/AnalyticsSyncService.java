package com.tuandev.wb_agent_be.service;

import com.tuandev.wb_agent_be.domain.entity.AnalyticsAggregationLevel;
import com.tuandev.wb_agent_be.domain.entity.WbShopCredentialsEntity;
import com.tuandev.wb_agent_be.domain.entity.WbShopEntity;
import com.tuandev.wb_agent_be.domain.repository.WbShopCredentialsRepository;
import com.tuandev.wb_agent_be.integration.wb.client.WbApiClient;
import com.tuandev.wb_agent_be.integration.wb.dto.WbAnalyticsHistoryRequest;
import com.tuandev.wb_agent_be.integration.wb.dto.WbAnalyticsHistoryResponse;
import com.tuandev.wb_agent_be.integration.wb.dto.WbAnalyticsPeriodRequest;
import com.tuandev.wb_agent_be.integration.wb.dto.WbAnalyticsProductsResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class AnalyticsSyncService {

    private static final int MAX_HISTORY_NM_IDS = 20;
    private static final int MAX_PERIOD_LIMIT = 1000;
    private static final int MAX_PERIOD_DAYS = 365;
    private static final int MAX_HISTORY_DAYS = 7;

    private final WbApiClient wbApiClient;
    private final ShopService shopService;
    private final WbShopCredentialsRepository credentialsRepository;
    private final WbCredentialsCryptoService credentialsCryptoService;
    private final AnalyticsSyncPersistenceService persistenceService;
    private final ShopSyncLockService syncLockService;
    private final WbShopRateLimiterService rateLimiterService;

    public void syncAnalytics(Long userId, Long shopId, int limit, int periodDays, boolean onePageOnly) {
        shopService.getOwnedShopOrThrow(userId, shopId);
        syncAnalyticsForShop(shopId, limit, periodDays, onePageOnly);
    }

    public void syncAnalyticsForShop(Long shopId, int limit, int periodDays, boolean onePageOnly) {
        validateRequest(limit, periodDays);

        WbShopEntity shop = shopService.getShopOrThrow(shopId);
        WbShopCredentialsEntity credentials = credentialsRepository.findById(shopId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Shop credentials not found"));

        String lockToken = syncLockService.acquireAnalyticsSyncLock(shopId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "Analytics sync already in progress"));

        OffsetDateTime runStartedAt = OffsetDateTime.now();
        AnalyticsSyncPersistenceService.AnalyticsWindow window = buildWindow(periodDays);
        AnalyticsSyncPersistenceService.SyncRunContext syncContext = persistenceService.startSync(shopId, window, runStartedAt);
        int offset = syncContext.offset();
        int totalProcessed = 0;
        String apiKey = credentialsCryptoService.decrypt(credentials.getWbApiKeyEncrypted());

        try {
            boolean hasMore = true;
            while (hasMore) {
                rateLimiterService.acquireAnalyticsPermit(shopId);
                WbAnalyticsProductsResponse response = wbApiClient.getSalesFunnelProducts(
                        apiKey,
                        buildPeriodRequest(window, limit, offset)
                ).block();

                List<WbAnalyticsProductsResponse.ProductAnalytics> products = extractProducts(response);
                if (products.isEmpty()) {
                    break;
                }

                List<WbAnalyticsHistoryResponse> historyResponses = loadHistory(shopId, apiKey, window, products);
                int nextOffset = offset + products.size();

                AnalyticsSyncPersistenceService.PagePersistResult pageResult = persistenceService.persistPage(
                        shopId,
                        window,
                        AnalyticsAggregationLevel.DAY,
                        products,
                        response != null && response.getData() != null ? response.getData().getCurrency() : null,
                        historyResponses,
                        nextOffset,
                        OffsetDateTime.now()
                );
                totalProcessed += pageResult.recordsProcessed();
                offset = pageResult.nextOffset();
                hasMore = !onePageOnly && products.size() >= limit;
            }

            persistenceService.completeSync(syncContext.syncLogId(), shopId, totalProcessed);
        } catch (Exception ex) {
            persistenceService.failSync(syncContext.syncLogId(), shopId, totalProcessed, sanitizeError(ex));
            log.error("Error during WB analytics sync for shop {}", shopId, ex);
            throw ex;
        } finally {
            syncLockService.releaseAnalyticsSyncLock(shopId, lockToken);
        }
    }

    private List<WbAnalyticsHistoryResponse> loadHistory(Long shopId,
                                                         String apiKey,
                                                         AnalyticsSyncPersistenceService.AnalyticsWindow window,
                                                         List<WbAnalyticsProductsResponse.ProductAnalytics> products) {
        List<Long> nmIds = products.stream()
                .map(WbAnalyticsProductsResponse.ProductAnalytics::getProduct)
                .filter(product -> product != null && product.getNmId() != null)
                .map(WbAnalyticsProductsResponse.Product::getNmId)
                .distinct()
                .toList();

        List<WbAnalyticsHistoryResponse> historyResponses = new ArrayList<>();
        for (List<Long> batch : partition(nmIds, MAX_HISTORY_NM_IDS)) {
            rateLimiterService.acquireAnalyticsPermit(shopId);
            List<WbAnalyticsHistoryResponse> batchResponse = wbApiClient.getSalesFunnelProductHistory(
                    apiKey,
                    buildHistoryRequest(window, batch)
            ).block();
            if (batchResponse != null) {
                historyResponses.addAll(batchResponse);
            }
        }
        return historyResponses;
    }

    private List<WbAnalyticsProductsResponse.ProductAnalytics> extractProducts(WbAnalyticsProductsResponse response) {
        if (response == null || response.getData() == null || response.getData().getProducts() == null) {
            return List.of();
        }
        return response.getData().getProducts();
    }

    private WbAnalyticsPeriodRequest buildPeriodRequest(AnalyticsSyncPersistenceService.AnalyticsWindow window,
                                                        int limit,
                                                        int offset) {
        return WbAnalyticsPeriodRequest.builder()
                .selectedPeriod(WbAnalyticsPeriodRequest.Period.builder()
                        .start(window.selectedStartDate().toString())
                        .end(window.selectedEndDate().toString())
                        .build())
                .pastPeriod(WbAnalyticsPeriodRequest.Period.builder()
                        .start(window.pastStartDate().toString())
                        .end(window.pastEndDate().toString())
                        .build())
                .nmIds(List.of())
                .skipDeletedNm(true)
                .limit(limit)
                .offset(offset)
                .build();
    }

    private WbAnalyticsHistoryRequest buildHistoryRequest(AnalyticsSyncPersistenceService.AnalyticsWindow window,
                                                          List<Long> nmIds) {
        return WbAnalyticsHistoryRequest.builder()
                .selectedPeriod(WbAnalyticsHistoryRequest.Period.builder()
                        .start(window.historyStartDate().toString())
                        .end(window.historyEndDate().toString())
                        .build())
                .nmIds(nmIds)
                .skipDeletedNm(true)
                .aggregationLevel("day")
                .build();
    }

    private AnalyticsSyncPersistenceService.AnalyticsWindow buildWindow(int periodDays) {
        LocalDate selectedEnd = LocalDate.now(ZoneOffset.UTC).minusDays(1);
        LocalDate selectedStart = selectedEnd.minusDays(periodDays - 1L);
        LocalDate pastEnd = selectedStart.minusDays(1);
        LocalDate pastStart = pastEnd.minusDays(periodDays - 1L);
        int historyDays = Math.min(periodDays, MAX_HISTORY_DAYS);
        LocalDate historyEnd = selectedEnd;
        LocalDate historyStart = historyEnd.minusDays(historyDays - 1L);
        return new AnalyticsSyncPersistenceService.AnalyticsWindow(
                selectedStart,
                selectedEnd,
                pastStart,
                pastEnd,
                historyStart,
                historyEnd
        );
    }

    private List<List<Long>> partition(List<Long> values, int batchSize) {
        List<List<Long>> partitions = new ArrayList<>();
        for (int index = 0; index < values.size(); index += batchSize) {
            partitions.add(values.subList(index, Math.min(index + batchSize, values.size())));
        }
        return partitions;
    }

    private void validateRequest(int limit, int periodDays) {
        if (limit <= 0 || limit > MAX_PERIOD_LIMIT) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "limit must be between 1 and " + MAX_PERIOD_LIMIT);
        }
        if (periodDays <= 0 || periodDays > MAX_PERIOD_DAYS) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "periodDays must be between 1 and " + MAX_PERIOD_DAYS);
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
