package com.tuandev.wb_agent_be.service;

import com.tuandev.wb_agent_be.domain.entity.AiAnalysisIntent;
import com.tuandev.wb_agent_be.domain.entity.WbAnalyticsProductHistoryEntity;
import com.tuandev.wb_agent_be.domain.entity.WbAnalyticsProductSnapshotEntity;
import com.tuandev.wb_agent_be.domain.entity.WbCardEntity;
import com.tuandev.wb_agent_be.domain.entity.WbStockLevelEntity;
import com.tuandev.wb_agent_be.domain.repository.WbAnalyticsProductHistoryRepository;
import com.tuandev.wb_agent_be.domain.repository.WbAnalyticsProductSnapshotRepository;
import com.tuandev.wb_agent_be.domain.repository.WbCardRepository;
import com.tuandev.wb_agent_be.domain.repository.WbStockLevelRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class AiContextDataService {

    private static final int LOW_STOCK_THRESHOLD = 5;
    private static final int SLOW_MOVER_STOCK_THRESHOLD = 10;
    private static final int AD_CANDIDATE_STOCK_THRESHOLD = 15;

    private final WbCardRepository cardRepository;
    private final WbStockLevelRepository stockLevelRepository;
    private final WbAnalyticsProductSnapshotRepository snapshotRepository;
    private final WbAnalyticsProductHistoryRepository historyRepository;

    @Transactional(readOnly = true)
    public Map<String, Object> buildContext(Long shopId,
                                            AiAnalysisIntent intent,
                                            int windowDays,
                                            int limit,
                                            Map<String, Object> filters) {
        FilterOptions filterOptions = parseFilters(filters);

        List<WbCardEntity> cards = cardRepository.findAllByShop_ShopIdOrderByNmIdAsc(shopId).stream()
                .filter(card -> filterOptions.includeInactive() || Boolean.TRUE.equals(card.getIsActive()))
                .filter(card -> filterOptions.nmIds().isEmpty() || filterOptions.nmIds().contains(card.getNmId()))
                .filter(card -> filterOptions.subjectNames().isEmpty() || filterOptions.subjectNames().contains(normalize(card.getSubjectName())))
                .toList();

        List<WbStockLevelEntity> stockLevels = stockLevelRepository.findAllByShop_ShopIdOrderByWarehouse_WbWarehouseIdAscCardSize_ChrtIdAsc(shopId);
        List<WbAnalyticsProductSnapshotEntity> snapshots = snapshotRepository.findAllByShop_ShopIdOrderByNmIdAsc(shopId);
        List<WbAnalyticsProductHistoryEntity> historyRows = historyRepository.findAllByShop_ShopIdOrderByNmIdAscBucketDateAsc(shopId);

        Map<Long, StockAggregate> stockByNmId = aggregateStock(stockLevels);
        Map<Long, WbAnalyticsProductSnapshotEntity> latestSnapshotByNmId = latestSnapshots(snapshots);
        HistoryWindow historyWindow = buildHistoryWindow(historyRows, windowDays);
        Map<Long, HistoryAggregate> historyByNmId = aggregateHistory(historyRows, historyWindow);

        List<ProductSignal> signals = cards.stream()
                .map(card -> toSignal(card, stockByNmId.get(card.getNmId()), latestSnapshotByNmId.get(card.getNmId()), historyByNmId.get(card.getNmId())))
                .toList();

        List<ProductSignal> selectedSignals = selectSignalsForIntent(intent, signals, limit);
        return contextDocument(shopId, intent, windowDays, limit, filters, signals, selectedSignals, historyWindow, latestSnapshotByNmId);
    }

    private Map<String, Object> contextDocument(Long shopId,
                                                AiAnalysisIntent intent,
                                                int windowDays,
                                                int limit,
                                                Map<String, Object> filters,
                                                List<ProductSignal> allSignals,
                                                List<ProductSignal> selectedSignals,
                                                HistoryWindow historyWindow,
                                                Map<Long, WbAnalyticsProductSnapshotEntity> latestSnapshotByNmId) {
        int totalStockUnits = allSignals.stream().mapToInt(ProductSignal::totalStock).sum();
        long outOfStockProducts = allSignals.stream().filter(signal -> signal.totalStock() == 0).count();
        long lowStockProducts = allSignals.stream().filter(signal -> signal.totalStock() > 0 && signal.totalStock() <= LOW_STOCK_THRESHOLD).count();
        long analyticsCoveredProducts = allSignals.stream().filter(signal -> signal.snapshot() != null).count();
        long historyCoveredProducts = allSignals.stream().filter(signal -> signal.history() != null).count();

        Optional<LocalDate> latestAnalyticsEndDate = latestSnapshotByNmId.values().stream()
                .map(WbAnalyticsProductSnapshotEntity::getSelectedEndDate)
                .filter(Objects::nonNull)
                .max(LocalDate::compareTo);

        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("shopId", shopId);
        summary.put("intent", intent.name());
        summary.put("requestedWindowDays", windowDays);
        summary.put("candidateCount", selectedSignals.size());
        summary.put("trackedProductCount", allSignals.size());
        summary.put("analyticsCoveredProducts", analyticsCoveredProducts);
        summary.put("historyCoveredProducts", historyCoveredProducts);
        summary.put("outOfStockProducts", outOfStockProducts);
        summary.put("lowStockProducts", lowStockProducts);
        summary.put("totalStockUnits", totalStockUnits);
        summary.put("latestAnalyticsEndDate", formatDate(latestAnalyticsEndDate.orElse(null)));
        summary.put("historyWindowStart", formatDate(historyWindow.startDate()));
        summary.put("historyWindowEnd", formatDate(historyWindow.endDate()));
        summary.put("generatedAt", OffsetDateTime.now().toString());

        Map<String, Object> thresholds = new LinkedHashMap<>();
        thresholds.put("lowStock", LOW_STOCK_THRESHOLD);
        thresholds.put("slowMoverStock", SLOW_MOVER_STOCK_THRESHOLD);
        thresholds.put("adCandidateStock", AD_CANDIDATE_STOCK_THRESHOLD);

        Map<String, Object> heuristics = new LinkedHashMap<>();
        heuristics.put("intentRule", intentHeuristic(intent));
        heuristics.put("thresholds", thresholds);

        Map<String, Object> context = new LinkedHashMap<>();
        context.put("intent", intent.name());
        context.put("filters", filters == null ? Map.of() : filters);
        context.put("shop_summary", summary);
        context.put("heuristics", heuristics);
        context.put("products", selectedSignals.stream().map(this::productDocument).toList());
        return context;
    }

    private String intentHeuristic(AiAnalysisIntent intent) {
        return switch (intent) {
            case INVENTORY_HEALTH -> "Prioritize stock risk, demand pressure, and size-level availability gaps.";
            case SLOW_MOVERS -> "Prioritize products with high stock but weak order velocity or declining demand.";
            case AD_CANDIDATES -> "Prioritize products with healthy stock, strong conversion, and positive demand signals.";
            case SEASONAL_OPPORTUNITIES -> "Prioritize products with positive short-term momentum and demand growth.";
            case SHOP_HEALTH_SUMMARY,
                    TOP_PRIORITIES_TODAY,
                    EXPLAIN_PROBLEM,
                    EXPLAIN_RECOMMENDATION,
                    EXPLAIN_ACTION,
                    WHAT_SHOULD_I_FIX_FIRST -> "Use the dedicated copilot context builder for seller-facing operational explanations.";
        };
    }

    private Map<String, Object> productDocument(ProductSignal signal) {
        Map<String, Object> product = new LinkedHashMap<>();
        product.put("nmId", signal.card().getNmId());
        product.put("title", signal.card().getTitle());
        product.put("brand", signal.card().getBrand());
        product.put("vendorCode", signal.card().getVendorCode());
        product.put("subjectName", signal.card().getSubjectName());
        product.put("isActive", signal.card().getIsActive());
        product.put("stock", stockDocument(signal));
        product.put("analytics", analyticsDocument(signal.snapshot()));
        product.put("history", historyDocument(signal.history()));
        return product;
    }

    private Map<String, Object> stockDocument(ProductSignal signal) {
        Map<String, Object> stock = new LinkedHashMap<>();
        stock.put("totalUnits", signal.totalStock());
        stock.put("warehouseCount", signal.warehouseCount());
        stock.put("trackedSizeCount", signal.trackedSizeCount());
        stock.put("zeroStockSizeCount", signal.zeroStockSizeCount());
        stock.put("outOfStock", signal.totalStock() == 0);
        stock.put("lowStock", signal.totalStock() > 0 && signal.totalStock() <= LOW_STOCK_THRESHOLD);
        return stock;
    }

    private Map<String, Object> analyticsDocument(WbAnalyticsProductSnapshotEntity snapshot) {
        if (snapshot == null) {
            return Map.of();
        }

        Map<String, Object> analytics = new LinkedHashMap<>();
        analytics.put("selectedStartDate", formatDate(snapshot.getSelectedStartDate()));
        analytics.put("selectedEndDate", formatDate(snapshot.getSelectedEndDate()));
        analytics.put("selectedOpenCount", snapshot.getSelectedOpenCount());
        analytics.put("selectedCartCount", snapshot.getSelectedCartCount());
        analytics.put("selectedOrderCount", snapshot.getSelectedOrderCount());
        analytics.put("selectedOrderSum", snapshot.getSelectedOrderSum());
        analytics.put("selectedBuyoutCount", snapshot.getSelectedBuyoutCount());
        analytics.put("selectedBuyoutSum", snapshot.getSelectedBuyoutSum());
        analytics.put("selectedAddToCartPercent", snapshot.getSelectedAddToCartPercent());
        analytics.put("selectedCartToOrderPercent", snapshot.getSelectedCartToOrderPercent());
        analytics.put("selectedBuyoutPercent", snapshot.getSelectedBuyoutPercent());
        analytics.put("comparisonOpenCountDynamic", snapshot.getComparisonOpenCountDynamic());
        analytics.put("comparisonOrderCountDynamic", snapshot.getComparisonOrderCountDynamic());
        analytics.put("comparisonOrderSumDynamic", snapshot.getComparisonOrderSumDynamic());
        analytics.put("wbStock", snapshot.getWbStock());
        analytics.put("mpStock", snapshot.getMpStock());
        analytics.put("currency", snapshot.getCurrency());
        return analytics;
    }

    private Map<String, Object> historyDocument(HistoryAggregate history) {
        if (history == null) {
            return Map.of();
        }

        Map<String, Object> historyDocument = new LinkedHashMap<>();
        historyDocument.put("windowStartDate", formatDate(history.windowStartDate()));
        historyDocument.put("windowEndDate", formatDate(history.windowEndDate()));
        historyDocument.put("days", history.days());
        historyDocument.put("openCount", history.openCount());
        historyDocument.put("cartCount", history.cartCount());
        historyDocument.put("orderCount", history.orderCount());
        historyDocument.put("orderSum", history.orderSum());
        historyDocument.put("buyoutCount", history.buyoutCount());
        historyDocument.put("buyoutSum", history.buyoutSum());
        historyDocument.put("wishlistCount", history.wishlistCount());
        historyDocument.put("orderTrendDelta", history.orderTrendDelta());
        historyDocument.put("openTrendDelta", history.openTrendDelta());
        historyDocument.put("averageCartToOrderConversion", history.averageCartToOrderConversion());
        historyDocument.put("averageAddToCartConversion", history.averageAddToCartConversion());
        return historyDocument;
    }

    private ProductSignal toSignal(WbCardEntity card,
                                   StockAggregate stock,
                                   WbAnalyticsProductSnapshotEntity snapshot,
                                   HistoryAggregate history) {
        StockAggregate safeStock = stock == null ? StockAggregate.empty() : stock;
        return new ProductSignal(
                card,
                snapshot,
                history,
                safeStock.totalStock(),
                safeStock.warehouseIds().size(),
                safeStock.sizeIds().size(),
                safeStock.zeroStockSizeCount()
        );
    }

    private List<ProductSignal> selectSignalsForIntent(AiAnalysisIntent intent, List<ProductSignal> signals, int limit) {
        return (switch (intent) {
            case INVENTORY_HEALTH -> filterAndSort(signals,
                    signal -> signal.totalStock() <= LOW_STOCK_THRESHOLD || signal.zeroStockSizeCount() > 0,
                    Comparator.comparingInt((ProductSignal signal) -> demandPressure(signal)).reversed()
                            .thenComparingInt(ProductSignal::totalStock)
                            .thenComparing(signal -> signal.card().getNmId()));
            case SLOW_MOVERS -> filterAndSort(signals,
                    signal -> signal.totalStock() >= SLOW_MOVER_STOCK_THRESHOLD && orderVelocity(signal) <= 2,
                    Comparator.comparingInt(ProductSignal::totalStock).reversed()
                            .thenComparingInt(this::orderVelocity)
                            .thenComparing(signal -> signal.card().getNmId()));
            case AD_CANDIDATES -> filterAndSort(signals,
                    signal -> signal.totalStock() >= AD_CANDIDATE_STOCK_THRESHOLD
                            && conversionRate(signal) >= 10
                            && orderVelocity(signal) >= 2
                            && demandMomentum(signal) >= 0,
                    Comparator.<ProductSignal>comparingInt(this::orderVelocity).reversed()
                            .thenComparing(Comparator.comparingInt(this::conversionRate).reversed())
                            .thenComparing(Comparator.comparingInt(this::demandMomentum).reversed())
                            .thenComparing(signal -> signal.card().getNmId()));
            case SEASONAL_OPPORTUNITIES -> filterAndSort(signals,
                    signal -> signal.totalStock() >= LOW_STOCK_THRESHOLD && demandMomentum(signal) > 0,
                    Comparator.<ProductSignal>comparingInt(this::demandMomentum).reversed()
                            .thenComparing(Comparator.comparingInt(this::orderVelocity).reversed())
                            .thenComparing(signal -> signal.card().getNmId()));
            case SHOP_HEALTH_SUMMARY,
                    TOP_PRIORITIES_TODAY,
                    EXPLAIN_PROBLEM,
                    EXPLAIN_RECOMMENDATION,
                    EXPLAIN_ACTION,
                    WHAT_SHOULD_I_FIX_FIRST -> List.<ProductSignal>of();
        }).stream().limit(limit).toList();
    }

    private List<ProductSignal> filterAndSort(List<ProductSignal> signals,
                                              Predicate<ProductSignal> predicate,
                                              Comparator<ProductSignal> comparator) {
        List<ProductSignal> filtered = signals.stream().filter(predicate).sorted(comparator).toList();
        return filtered.isEmpty() ? signals.stream().sorted(comparator).limit(5).toList() : filtered;
    }

    private int demandPressure(ProductSignal signal) {
        return orderVelocity(signal) * 10 + openVelocity(signal);
    }

    private int orderVelocity(ProductSignal signal) {
        long historyOrders = signal.history() != null ? signal.history().orderCount() : 0;
        long selectedOrders = signal.snapshot() != null && signal.snapshot().getSelectedOrderCount() != null
                ? signal.snapshot().getSelectedOrderCount()
                : 0;
        return Math.toIntExact(historyOrders + selectedOrders);
    }

    private int openVelocity(ProductSignal signal) {
        long historyOpens = signal.history() != null ? signal.history().openCount() : 0;
        long selectedOpens = signal.snapshot() != null && signal.snapshot().getSelectedOpenCount() != null
                ? signal.snapshot().getSelectedOpenCount()
                : 0;
        return Math.toIntExact(historyOpens + selectedOpens);
    }

    private int conversionRate(ProductSignal signal) {
        if (signal.snapshot() != null && signal.snapshot().getSelectedCartToOrderPercent() != null) {
            return signal.snapshot().getSelectedCartToOrderPercent();
        }
        return signal.history() != null ? signal.history().averageCartToOrderConversion() : 0;
    }

    private int demandMomentum(ProductSignal signal) {
        int snapshotDynamic = signal.snapshot() != null && signal.snapshot().getComparisonOrderCountDynamic() != null
                ? signal.snapshot().getComparisonOrderCountDynamic()
                : 0;
        int historyDynamic = signal.history() != null ? signal.history().orderTrendDelta() : 0;
        return snapshotDynamic + historyDynamic;
    }

    private Map<Long, StockAggregate> aggregateStock(List<WbStockLevelEntity> stockLevels) {
        Map<Long, StockAggregateBuilder> builders = new HashMap<>();
        for (WbStockLevelEntity stockLevel : stockLevels) {
            Long nmId = stockLevel.getCard().getNmId();
            StockAggregateBuilder builder = builders.computeIfAbsent(nmId, ignored -> new StockAggregateBuilder());
            builder.totalStock += Math.max(stockLevel.getAmount(), 0);
            builder.warehouseIds.add(stockLevel.getWarehouse().getId());
            builder.sizeIds.add(stockLevel.getCardSize().getId());
            builder.amountBySize.merge(stockLevel.getCardSize().getId(), stockLevel.getAmount(), Integer::sum);
        }
        return builders.entrySet().stream().collect(Collectors.toMap(Map.Entry::getKey, entry -> entry.getValue().build()));
    }

    private Map<Long, WbAnalyticsProductSnapshotEntity> latestSnapshots(List<WbAnalyticsProductSnapshotEntity> snapshots) {
        return snapshots.stream().collect(Collectors.toMap(
                WbAnalyticsProductSnapshotEntity::getNmId,
                snapshot -> snapshot,
                (left, right) -> latestSnapshot(left, right)
        ));
    }

    private WbAnalyticsProductSnapshotEntity latestSnapshot(WbAnalyticsProductSnapshotEntity left,
                                                            WbAnalyticsProductSnapshotEntity right) {
        Comparator<WbAnalyticsProductSnapshotEntity> comparator = Comparator
                .comparing(WbAnalyticsProductSnapshotEntity::getSelectedEndDate, Comparator.nullsLast(LocalDate::compareTo))
                .thenComparing(WbAnalyticsProductSnapshotEntity::getSyncedAt, Comparator.nullsLast(OffsetDateTime::compareTo));
        return comparator.compare(left, right) >= 0 ? left : right;
    }

    private HistoryWindow buildHistoryWindow(List<WbAnalyticsProductHistoryEntity> historyRows, int windowDays) {
        Optional<LocalDate> latestBucket = historyRows.stream()
                .map(WbAnalyticsProductHistoryEntity::getBucketDate)
                .filter(Objects::nonNull)
                .max(LocalDate::compareTo);

        LocalDate endDate = latestBucket.orElse(LocalDate.now().minusDays(1));
        return new HistoryWindow(endDate.minusDays(windowDays - 1L), endDate);
    }

    private Map<Long, HistoryAggregate> aggregateHistory(List<WbAnalyticsProductHistoryEntity> historyRows, HistoryWindow window) {
        Map<Long, List<WbAnalyticsProductHistoryEntity>> grouped = historyRows.stream()
                .filter(row -> row.getBucketDate() != null
                        && !row.getBucketDate().isBefore(window.startDate())
                        && !row.getBucketDate().isAfter(window.endDate()))
                .collect(Collectors.groupingBy(WbAnalyticsProductHistoryEntity::getNmId));

        Map<Long, HistoryAggregate> result = new HashMap<>();
        for (Map.Entry<Long, List<WbAnalyticsProductHistoryEntity>> entry : grouped.entrySet()) {
            List<WbAnalyticsProductHistoryEntity> rows = entry.getValue().stream()
                    .sorted(Comparator.comparing(WbAnalyticsProductHistoryEntity::getBucketDate))
                    .toList();
            WbAnalyticsProductHistoryEntity first = rows.getFirst();
            WbAnalyticsProductHistoryEntity last = rows.getLast();
            int size = rows.size();
            int avgCartToOrder = (int) Math.round(rows.stream()
                    .map(WbAnalyticsProductHistoryEntity::getCartToOrderConversion)
                    .filter(Objects::nonNull)
                    .mapToInt(Integer::intValue)
                    .average()
                    .orElse(0));
            int avgAddToCart = (int) Math.round(rows.stream()
                    .map(WbAnalyticsProductHistoryEntity::getAddToCartConversion)
                    .filter(Objects::nonNull)
                    .mapToInt(Integer::intValue)
                    .average()
                    .orElse(0));

            result.put(entry.getKey(), new HistoryAggregate(
                    window.startDate(),
                    window.endDate(),
                    size,
                    rows.stream().map(WbAnalyticsProductHistoryEntity::getOpenCount).filter(Objects::nonNull).mapToLong(Long::longValue).sum(),
                    rows.stream().map(WbAnalyticsProductHistoryEntity::getCartCount).filter(Objects::nonNull).mapToLong(Long::longValue).sum(),
                    rows.stream().map(WbAnalyticsProductHistoryEntity::getOrderCount).filter(Objects::nonNull).mapToLong(Long::longValue).sum(),
                    rows.stream().map(WbAnalyticsProductHistoryEntity::getOrderSum).filter(Objects::nonNull).mapToLong(Long::longValue).sum(),
                    rows.stream().map(WbAnalyticsProductHistoryEntity::getBuyoutCount).filter(Objects::nonNull).mapToLong(Long::longValue).sum(),
                    rows.stream().map(WbAnalyticsProductHistoryEntity::getBuyoutSum).filter(Objects::nonNull).mapToLong(Long::longValue).sum(),
                    rows.stream().map(WbAnalyticsProductHistoryEntity::getAddToWishlistCount).filter(Objects::nonNull).mapToLong(Long::longValue).sum(),
                    Math.toIntExact(safeLong(last.getOrderCount()) - safeLong(first.getOrderCount())),
                    Math.toIntExact(safeLong(last.getOpenCount()) - safeLong(first.getOpenCount())),
                    avgCartToOrder,
                    avgAddToCart
            ));
        }
        return result;
    }

    private long safeLong(Long value) {
        return value == null ? 0 : value;
    }

    private FilterOptions parseFilters(Map<String, Object> filters) {
        if (filters == null || filters.isEmpty()) {
            return new FilterOptions(Set.of(), Set.of(), false);
        }

        return new FilterOptions(
                coerceLongSet(filters.get("nmIds")),
                coerceStringSet(filters.get("subjectNames")),
                coerceBoolean(filters.get("includeInactive"))
        );
    }

    private Set<Long> coerceLongSet(Object value) {
        if (!(value instanceof Collection<?> collection)) {
            return Set.of();
        }

        Set<Long> result = new LinkedHashSet<>();
        for (Object item : collection) {
            if (item instanceof Number number) {
                result.add(number.longValue());
            } else if (item instanceof String stringValue && !stringValue.isBlank()) {
                result.add(Long.parseLong(stringValue));
            }
        }
        return result;
    }

    private Set<String> coerceStringSet(Object value) {
        if (!(value instanceof Collection<?> collection)) {
            return Set.of();
        }

        Set<String> result = new LinkedHashSet<>();
        for (Object item : collection) {
            if (item instanceof String stringValue && !stringValue.isBlank()) {
                result.add(normalize(stringValue));
            }
        }
        return result;
    }

    private boolean coerceBoolean(Object value) {
        if (value instanceof Boolean booleanValue) {
            return booleanValue;
        }
        if (value instanceof String stringValue) {
            return Boolean.parseBoolean(stringValue);
        }
        return false;
    }

    private String normalize(String value) {
        return value == null ? null : value.trim().toLowerCase(Locale.ROOT);
    }

    private String formatDate(LocalDate value) {
        return value == null ? null : value.toString();
    }

    private record FilterOptions(Set<Long> nmIds, Set<String> subjectNames, boolean includeInactive) {
    }

    private record ProductSignal(WbCardEntity card,
                                 WbAnalyticsProductSnapshotEntity snapshot,
                                 HistoryAggregate history,
                                 int totalStock,
                                 int warehouseCount,
                                 int trackedSizeCount,
                                 int zeroStockSizeCount) {
    }

    private record HistoryAggregate(LocalDate windowStartDate,
                                    LocalDate windowEndDate,
                                    int days,
                                    long openCount,
                                    long cartCount,
                                    long orderCount,
                                    long orderSum,
                                    long buyoutCount,
                                    long buyoutSum,
                                    long wishlistCount,
                                    int orderTrendDelta,
                                    int openTrendDelta,
                                    int averageCartToOrderConversion,
                                    int averageAddToCartConversion) {
    }

    private record HistoryWindow(LocalDate startDate, LocalDate endDate) {
    }

    private record StockAggregate(int totalStock, Set<Long> warehouseIds, Set<Long> sizeIds, int zeroStockSizeCount) {
        private static StockAggregate empty() {
            return new StockAggregate(0, Set.of(), Set.of(), 0);
        }
    }

    private static final class StockAggregateBuilder {
        private int totalStock;
        private final Set<Long> warehouseIds = new LinkedHashSet<>();
        private final Set<Long> sizeIds = new LinkedHashSet<>();
        private final Map<Long, Integer> amountBySize = new HashMap<>();

        private StockAggregate build() {
            int zeroStockSizeCount = (int) amountBySize.values().stream().filter(amount -> amount <= 0).count();
            return new StockAggregate(totalStock, warehouseIds, sizeIds, zeroStockSizeCount);
        }
    }
}
