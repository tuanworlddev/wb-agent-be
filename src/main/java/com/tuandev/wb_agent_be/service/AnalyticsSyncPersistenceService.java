package com.tuandev.wb_agent_be.service;

import com.tuandev.wb_agent_be.domain.entity.AnalyticsAggregationLevel;
import com.tuandev.wb_agent_be.domain.entity.SyncStatus;
import com.tuandev.wb_agent_be.domain.entity.SyncType;
import com.tuandev.wb_agent_be.domain.entity.WbAnalyticsProductHistoryEntity;
import com.tuandev.wb_agent_be.domain.entity.WbAnalyticsProductSnapshotEntity;
import com.tuandev.wb_agent_be.domain.entity.WbCardEntity;
import com.tuandev.wb_agent_be.domain.entity.WbShopEntity;
import com.tuandev.wb_agent_be.domain.entity.WbSyncLogEntity;
import com.tuandev.wb_agent_be.domain.entity.WbSyncStateEntity;
import com.tuandev.wb_agent_be.domain.repository.WbAnalyticsProductHistoryRepository;
import com.tuandev.wb_agent_be.domain.repository.WbAnalyticsProductSnapshotRepository;
import com.tuandev.wb_agent_be.domain.repository.WbCardRepository;
import com.tuandev.wb_agent_be.domain.repository.WbShopRepository;
import com.tuandev.wb_agent_be.domain.repository.WbSyncLogRepository;
import com.tuandev.wb_agent_be.domain.repository.WbSyncStateRepository;
import com.tuandev.wb_agent_be.integration.wb.dto.WbAnalyticsHistoryResponse;
import com.tuandev.wb_agent_be.integration.wb.dto.WbAnalyticsProductsResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class AnalyticsSyncPersistenceService {

    private static final String SYNC_NAME = "analytics";

    private final WbAnalyticsProductSnapshotRepository snapshotRepository;
    private final WbAnalyticsProductHistoryRepository historyRepository;
    private final WbCardRepository cardRepository;
    private final WbSyncStateRepository syncStateRepository;
    private final WbSyncLogRepository syncLogRepository;
    private final WbShopRepository shopRepository;
    private final ShopSyncStateService syncStateService;

    @Transactional
    public SyncRunContext startSync(Long shopId, AnalyticsWindow window, OffsetDateTime startedAt) {
        WbShopEntity shopRef = shopRepository.getReferenceById(shopId);

        WbSyncLogEntity syncLog = new WbSyncLogEntity();
        syncLog.setShop(shopRef);
        syncLog.setSyncName(SYNC_NAME);
        syncLog.setStartedAt(startedAt);
        syncLog.setStatus(SyncStatus.IN_PROGRESS);
        syncLog.setRecordsProcessed(0);
        syncLog = syncLogRepository.save(syncLog);

        WbSyncStateEntity existingState = syncStateRepository.findByShopIdAndSyncName(shopId, SYNC_NAME)
                .orElseGet(() -> {
                    WbSyncStateEntity state = new WbSyncStateEntity();
                    state.setShopId(shopId);
                    state.setSyncName(SYNC_NAME);
                    return state;
                });

        boolean resumeCurrentWindow = existingState.getStatus() == SyncStatus.FAILED
                && Objects.equals(existingState.getWindowStartDate(), window.selectedStartDate())
                && Objects.equals(existingState.getWindowEndDate(), window.selectedEndDate())
                && Objects.equals(existingState.getComparisonWindowStartDate(), window.pastStartDate())
                && Objects.equals(existingState.getComparisonWindowEndDate(), window.pastEndDate());

        WbSyncStateEntity syncState = syncStateService.markStarted(shopId, SyncType.ANALYTICS, startedAt);
        syncState.setWindowStartDate(window.selectedStartDate());
        syncState.setWindowEndDate(window.selectedEndDate());
        syncState.setComparisonWindowStartDate(window.pastStartDate());
        syncState.setComparisonWindowEndDate(window.pastEndDate());
        syncState.setCursorOffset(resumeCurrentWindow ? defaultOffset(existingState.getCursorOffset()) : 0);
        syncState = syncStateRepository.save(syncState);

        return new SyncRunContext(syncLog.getId(), defaultOffset(syncState.getCursorOffset()));
    }

    @Transactional
    public PagePersistResult persistPage(Long shopId,
                                         AnalyticsWindow window,
                                         AnalyticsAggregationLevel aggregationLevel,
                                         List<WbAnalyticsProductsResponse.ProductAnalytics> products,
                                         String currency,
                                         List<WbAnalyticsHistoryResponse> historyResponses,
                                         int nextOffset,
                                         OffsetDateTime seenAt) {
        WbShopEntity shopRef = shopRepository.getReferenceById(shopId);

        List<Long> nmIds = extractNmIds(products);
        Map<Long, WbCardEntity> cardsByNmId = cardRepository.findAllByShop_ShopIdAndNmIdIn(shopId, nmIds).stream()
                .collect(Collectors.toMap(WbCardEntity::getNmId, card -> card));

        Map<Long, WbAnalyticsProductSnapshotEntity> snapshotsByNmId = snapshotRepository
                .findAllByShop_ShopIdAndNmIdInAndSelectedStartDateAndSelectedEndDateAndPastStartDateAndPastEndDate(
                        shopId,
                        nmIds,
                        window.selectedStartDate(),
                        window.selectedEndDate(),
                        window.pastStartDate(),
                        window.pastEndDate()
                ).stream()
                .collect(Collectors.toMap(WbAnalyticsProductSnapshotEntity::getNmId, snapshot -> snapshot));

        for (WbAnalyticsProductsResponse.ProductAnalytics productAnalytics : products) {
            if (productAnalytics.getProduct() == null || productAnalytics.getProduct().getNmId() == null) {
                continue;
            }

            Long nmId = productAnalytics.getProduct().getNmId();
            WbAnalyticsProductSnapshotEntity snapshot = snapshotsByNmId.get(nmId);
            if (snapshot == null) {
                snapshot = new WbAnalyticsProductSnapshotEntity();
                snapshot.setShop(shopRef);
                snapshot.setNmId(nmId);
                snapshot.setSelectedStartDate(window.selectedStartDate());
                snapshot.setSelectedEndDate(window.selectedEndDate());
                snapshot.setPastStartDate(window.pastStartDate());
                snapshot.setPastEndDate(window.pastEndDate());
            }
            snapshot.setCard(cardsByNmId.get(nmId));
            mergeSnapshot(snapshot, productAnalytics, currency, seenAt);
            snapshotRepository.save(snapshot);
        }

        List<Long> historyNmIds = historyResponses.stream()
                .map(WbAnalyticsHistoryResponse::getProduct)
                .filter(Objects::nonNull)
                .map(WbAnalyticsHistoryResponse.Product::getNmId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();

        if (!historyNmIds.isEmpty()) {
            List<LocalDate> historyDates = historyResponses.stream()
                    .map(WbAnalyticsHistoryResponse::getHistory)
                    .filter(Objects::nonNull)
                    .flatMap(List::stream)
                    .map(WbAnalyticsHistoryResponse.HistoryPoint::getDate)
                    .filter(Objects::nonNull)
                    .map(LocalDate::parse)
                    .distinct()
                    .toList();

            Map<Long, Map<LocalDate, WbAnalyticsProductHistoryEntity>> historyByNmIdAndDate = historyDates.isEmpty()
                    ? new HashMap<>()
                    : historyRepository
                    .findAllByShop_ShopIdAndNmIdInAndAggregationLevelAndBucketDateIn(
                            shopId,
                            historyNmIds,
                            aggregationLevel,
                            historyDates
                    ).stream()
                    .collect(Collectors.groupingBy(
                            WbAnalyticsProductHistoryEntity::getNmId,
                            Collectors.toMap(WbAnalyticsProductHistoryEntity::getBucketDate, history -> history)
                    ));

            for (WbAnalyticsHistoryResponse historyResponse : historyResponses) {
                if (historyResponse.getProduct() == null || historyResponse.getProduct().getNmId() == null) {
                    continue;
                }
                Long nmId = historyResponse.getProduct().getNmId();
                Map<LocalDate, WbAnalyticsProductHistoryEntity> existingByDate = historyByNmIdAndDate
                        .computeIfAbsent(nmId, ignored -> new HashMap<>());
                if (historyResponse.getHistory() == null) {
                    continue;
                }
                for (WbAnalyticsHistoryResponse.HistoryPoint historyPoint : historyResponse.getHistory()) {
                    if (historyPoint.getDate() == null) {
                        continue;
                    }
                    LocalDate bucketDate = LocalDate.parse(historyPoint.getDate());
                    WbAnalyticsProductHistoryEntity entity = existingByDate.get(bucketDate);
                    if (entity == null) {
                        entity = new WbAnalyticsProductHistoryEntity();
                        entity.setShop(shopRef);
                        entity.setNmId(nmId);
                        entity.setAggregationLevel(aggregationLevel);
                        entity.setBucketDate(bucketDate);
                    }
                    entity.setCard(cardsByNmId.get(nmId));
                    mergeHistory(entity, historyResponse, historyPoint, seenAt);
                    historyRepository.save(entity);
                    existingByDate.put(bucketDate, entity);
                }
            }
        }

        WbSyncStateEntity syncState = syncStateRepository.findByShopIdAndSyncName(shopId, SYNC_NAME)
                .orElseThrow(() -> new IllegalStateException("Sync state not initialized"));
        syncState.setCursorOffset(nextOffset);
        syncState.setStatus(SyncStatus.IN_PROGRESS);
        syncStateRepository.save(syncState);

        return new PagePersistResult(products.size(), nextOffset);
    }

    @Transactional
    public void completeSync(Long syncLogId, Long shopId, int recordsProcessed) {
        OffsetDateTime completedAt = OffsetDateTime.now();

        WbSyncStateEntity syncState = syncStateRepository.findByShopIdAndSyncName(shopId, SYNC_NAME)
                .orElseThrow(() -> new IllegalStateException("Sync state not found"));
        syncState.setCursorOffset(0);
        syncStateRepository.save(syncState);
        syncStateService.markCompleted(shopId, SyncType.ANALYTICS, completedAt);

        WbSyncLogEntity syncLog = syncLogRepository.findById(syncLogId)
                .orElseThrow(() -> new IllegalStateException("Sync log not found"));
        syncLog.setRecordsProcessed(recordsProcessed);
        syncLog.setFinishedAt(completedAt);
        syncLog.setStatus(SyncStatus.COMPLETED);
        syncLogRepository.save(syncLog);
    }

    @Transactional
    public void failSync(Long syncLogId, Long shopId, int recordsProcessed, String errorMessage) {
        syncStateService.markFailed(shopId, SyncType.ANALYTICS, OffsetDateTime.now());

        syncLogRepository.findById(syncLogId).ifPresent(syncLog -> {
            syncLog.setRecordsProcessed(recordsProcessed);
            syncLog.setFinishedAt(OffsetDateTime.now());
            syncLog.setStatus(SyncStatus.FAILED);
            syncLog.setErrorMessage(errorMessage);
            syncLogRepository.save(syncLog);
        });
    }

    private List<Long> extractNmIds(Collection<WbAnalyticsProductsResponse.ProductAnalytics> products) {
        return products.stream()
                .map(WbAnalyticsProductsResponse.ProductAnalytics::getProduct)
                .filter(Objects::nonNull)
                .map(WbAnalyticsProductsResponse.Product::getNmId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
    }

    private void mergeSnapshot(WbAnalyticsProductSnapshotEntity snapshot,
                               WbAnalyticsProductsResponse.ProductAnalytics productAnalytics,
                               String currency,
                               OffsetDateTime seenAt) {
        WbAnalyticsProductsResponse.Product product = productAnalytics.getProduct();
        snapshot.setTitle(product.getTitle());
        snapshot.setVendorCode(product.getVendorCode());
        snapshot.setBrandName(product.getBrandName());
        snapshot.setSubjectId(product.getSubjectId());
        snapshot.setSubjectName(product.getSubjectName());
        snapshot.setCurrency(currency);
        snapshot.setProductRating(product.getProductRating());
        snapshot.setFeedbackRating(product.getFeedbackRating());
        snapshot.setTags(toJsonList(product.getTags()));

        if (product.getStocks() != null) {
            snapshot.setWbStock(product.getStocks().getWb());
            snapshot.setMpStock(product.getStocks().getMp());
            snapshot.setBalanceSum(product.getStocks().getBalanceSum());
        } else {
            snapshot.setWbStock(null);
            snapshot.setMpStock(null);
            snapshot.setBalanceSum(null);
        }

        Map<String, Object> selected = rawMap(productAnalytics.getStatistic() != null ? productAnalytics.getStatistic().getSelected() : null);
        Map<String, Object> past = rawMap(productAnalytics.getStatistic() != null ? productAnalytics.getStatistic().getPast() : null);
        Map<String, Object> comparison = rawMap(productAnalytics.getStatistic() != null ? productAnalytics.getStatistic().getComparison() : null);
        snapshot.setSelectedMetrics(selected);
        snapshot.setPastMetrics(past);
        snapshot.setComparisonMetrics(comparison);

        snapshot.setSelectedOpenCount(getLong(selected, "openCount"));
        snapshot.setSelectedCartCount(getLong(selected, "cartCount"));
        snapshot.setSelectedOrderCount(getLong(selected, "orderCount"));
        snapshot.setSelectedOrderSum(getLong(selected, "orderSum"));
        snapshot.setSelectedBuyoutCount(getLong(selected, "buyoutCount"));
        snapshot.setSelectedBuyoutSum(getLong(selected, "buyoutSum"));
        snapshot.setSelectedAddToCartPercent(getNestedInteger(selected, "conversions", "addToCartPercent"));
        snapshot.setSelectedCartToOrderPercent(getNestedInteger(selected, "conversions", "cartToOrderPercent"));
        snapshot.setSelectedBuyoutPercent(getNestedInteger(selected, "conversions", "buyoutPercent"));

        snapshot.setPastOpenCount(getLong(past, "openCount"));
        snapshot.setPastCartCount(getLong(past, "cartCount"));
        snapshot.setPastOrderCount(getLong(past, "orderCount"));
        snapshot.setPastOrderSum(getLong(past, "orderSum"));
        snapshot.setPastBuyoutCount(getLong(past, "buyoutCount"));
        snapshot.setPastBuyoutSum(getLong(past, "buyoutSum"));
        snapshot.setPastAddToCartPercent(getNestedInteger(past, "conversions", "addToCartPercent"));
        snapshot.setPastCartToOrderPercent(getNestedInteger(past, "conversions", "cartToOrderPercent"));
        snapshot.setPastBuyoutPercent(getNestedInteger(past, "conversions", "buyoutPercent"));

        snapshot.setComparisonOpenCountDynamic(getInteger(comparison, "openCountDynamic"));
        snapshot.setComparisonCartCountDynamic(getInteger(comparison, "cartCountDynamic"));
        snapshot.setComparisonOrderCountDynamic(getInteger(comparison, "orderCountDynamic"));
        snapshot.setComparisonOrderSumDynamic(getInteger(comparison, "orderSumDynamic"));
        snapshot.setComparisonBuyoutCountDynamic(getInteger(comparison, "buyoutCountDynamic"));
        snapshot.setComparisonBuyoutSumDynamic(getInteger(comparison, "buyoutSumDynamic"));
        snapshot.setSyncedAt(seenAt);
    }

    private void mergeHistory(WbAnalyticsProductHistoryEntity entity,
                              WbAnalyticsHistoryResponse historyResponse,
                              WbAnalyticsHistoryResponse.HistoryPoint historyPoint,
                              OffsetDateTime seenAt) {
        entity.setTitle(historyResponse.getProduct().getTitle());
        entity.setVendorCode(historyResponse.getProduct().getVendorCode());
        entity.setBrandName(historyResponse.getProduct().getBrandName());
        entity.setSubjectId(historyResponse.getProduct().getSubjectId());
        entity.setSubjectName(historyResponse.getProduct().getSubjectName());
        entity.setCurrency(historyResponse.getCurrency());
        entity.setOpenCount(historyPoint.getOpenCount());
        entity.setCartCount(historyPoint.getCartCount());
        entity.setOrderCount(historyPoint.getOrderCount());
        entity.setOrderSum(historyPoint.getOrderSum());
        entity.setBuyoutCount(historyPoint.getBuyoutCount());
        entity.setBuyoutSum(historyPoint.getBuyoutSum());
        entity.setBuyoutPercent(historyPoint.getBuyoutPercent());
        entity.setAddToCartConversion(historyPoint.getAddToCartConversion());
        entity.setCartToOrderConversion(historyPoint.getCartToOrderConversion());
        entity.setAddToWishlistCount(historyPoint.getAddToWishlistCount());
        entity.setSyncedAt(seenAt);
    }

    private List<Map<String, Object>> toJsonList(List<Map<String, Object>> source) {
        if (source == null) {
            return null;
        }
        List<Map<String, Object>> copied = new ArrayList<>();
        for (Map<String, Object> item : source) {
            copied.add(rawMap(item));
        }
        return copied;
    }

    private Map<String, Object> rawMap(Map<String, Object> source) {
        if (source == null) {
            return null;
        }
        Map<String, Object> copied = new LinkedHashMap<>();
        for (Map.Entry<String, Object> entry : source.entrySet()) {
            copied.put(entry.getKey(), copyValue(entry.getValue()));
        }
        return copied;
    }

    @SuppressWarnings("unchecked")
    private Integer getNestedInteger(Map<String, Object> source, String nestedKey, String key) {
        if (source == null) {
            return null;
        }
        Object nested = source.get(nestedKey);
        if (!(nested instanceof Map<?, ?> nestedMap)) {
            return null;
        }
        Object value = ((Map<String, Object>) nestedMap).get(key);
        return toInteger(value);
    }

    private Long getLong(Map<String, Object> source, String key) {
        if (source == null) {
            return null;
        }
        return toLong(source.get(key));
    }

    private Integer getInteger(Map<String, Object> source, String key) {
        if (source == null) {
            return null;
        }
        return toInteger(source.get(key));
    }

    private Long toLong(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Number number) {
            return number.longValue();
        }
        return Long.parseLong(value.toString());
    }

    private Integer toInteger(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Number number) {
            return number.intValue();
        }
        return Integer.parseInt(value.toString());
    }

    private int defaultOffset(Integer cursorOffset) {
        return cursorOffset == null ? 0 : Math.max(cursorOffset, 0);
    }

    @SuppressWarnings("unchecked")
    private Object copyValue(Object value) {
        if (value instanceof Map<?, ?> mapValue) {
            Map<String, Object> copied = new LinkedHashMap<>();
            for (Map.Entry<?, ?> entry : mapValue.entrySet()) {
                copied.put(String.valueOf(entry.getKey()), copyValue(entry.getValue()));
            }
            return copied;
        }
        if (value instanceof List<?> listValue) {
            List<Object> copied = new ArrayList<>();
            for (Object item : listValue) {
                copied.add(copyValue(item));
            }
            return copied;
        }
        return value;
    }

    private LocalDate historyWindowStart(AnalyticsWindow window) {
        return window.historyStartDate();
    }

    private LocalDate historyWindowEnd(AnalyticsWindow window) {
        return window.historyEndDate();
    }

    public record AnalyticsWindow(
            LocalDate selectedStartDate,
            LocalDate selectedEndDate,
            LocalDate pastStartDate,
            LocalDate pastEndDate,
            LocalDate historyStartDate,
            LocalDate historyEndDate
    ) {
    }

    public record SyncRunContext(Long syncLogId, int offset) {
    }

    public record PagePersistResult(int recordsProcessed, int nextOffset) {
    }
}
