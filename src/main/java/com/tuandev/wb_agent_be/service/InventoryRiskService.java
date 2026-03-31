package com.tuandev.wb_agent_be.service;

import com.tuandev.wb_agent_be.domain.dto.inventory.InventoryRiskListResponse;
import com.tuandev.wb_agent_be.domain.dto.inventory.InventoryRiskResponse;
import com.tuandev.wb_agent_be.domain.dto.inventory.InventoryRiskSort;
import com.tuandev.wb_agent_be.domain.entity.InventoryRiskLevel;
import com.tuandev.wb_agent_be.domain.entity.InventoryRiskType;
import com.tuandev.wb_agent_be.domain.entity.WbShopEntity;
import com.tuandev.wb_agent_be.domain.repository.WbStockLevelRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class InventoryRiskService {

    public static final int LOW_STOCK_THRESHOLD = 5;

    private final ShopService shopService;
    private final WbStockLevelRepository stockLevelRepository;
    private final ControlPlaneService controlPlaneService;

    public InventoryRiskListResponse listRisks(Long userId,
                                               Long shopId,
                                               InventoryRiskType type,
                                               Boolean activeOnly,
                                               InventoryRiskSort sort,
                                               int page,
                                               int size) {
        WbShopEntity shop = shopService.getOwnedShopOrThrow(userId, shopId);
        return listRisksForShop(shop, type, activeOnly, sort, page, size);
    }

    InventoryRiskListResponse listRisksForShop(WbShopEntity shop,
                                               InventoryRiskType type,
                                               Boolean activeOnly,
                                               InventoryRiskSort sort,
                                               int page,
                                               int size) {
        int normalizedPage = Math.max(page, 0);
        int normalizedSize = Math.min(Math.max(size, 1), 100);
        InventoryRiskSort normalizedSort = sort == null ? InventoryRiskSort.SCORE_DESC : sort;
        int lowStockThreshold = lowStockThreshold();

        List<InventoryRiskResponse> allRisks = stockLevelRepository
                .findInventoryRiskSignalsByShopId(shop.getShopId(), lowStockThreshold)
                .stream()
                .map(signal -> toRisk(signal, lowStockThreshold))
                .filter(risk -> risk != null)
                .filter(risk -> type == null || risk.riskType() == type)
                .filter(risk -> activeOnly == null || risk.cardActive() == activeOnly)
                .sorted(comparatorFor(normalizedSort))
                .toList();

        int fromIndex = Math.min(normalizedPage * normalizedSize, allRisks.size());
        int toIndex = Math.min(fromIndex + normalizedSize, allRisks.size());
        List<InventoryRiskResponse> pageItems = allRisks.subList(fromIndex, toIndex);
        int totalPages = allRisks.isEmpty() ? 0 : (int) Math.ceil((double) allRisks.size() / normalizedSize);

        return new InventoryRiskListResponse(
                pageItems,
                normalizedPage,
                normalizedSize,
                allRisks.size(),
                totalPages,
                normalizedSort
        );
    }

    private InventoryRiskResponse toRisk(WbStockLevelRepository.InventoryRiskSignalProjection signal, int lowStockThreshold) {
        long totalUnits = safeLong(signal.getTotalUnits());
        long trackedSizes = safeLong(signal.getTrackedSizes());
        long zeroStockSizes = safeLong(signal.getZeroStockSizes());
        long lowStockSizes = safeLong(signal.getLowStockSizes());
        boolean cardActive = Boolean.TRUE.equals(signal.getCardActive());

        if (trackedSizes <= 0) {
            return null;
        }

        InventoryRiskType riskType;
        InventoryRiskLevel riskLevel;
        int score;
        String reasonSummary;
        String suggestedAction;

        if (totalUnits <= 0 || zeroStockSizes == trackedSizes) {
            riskType = InventoryRiskType.OUT_OF_STOCK;
            riskLevel = InventoryRiskLevel.CRITICAL;
            score = clamp(92 + (cardActive ? 8 : -10));
            reasonSummary = "This product has no sellable stock across tracked sizes, so demand cannot convert.";
            suggestedAction = "Replenish immediately or pause demand-driving activity until stock returns.";
        } else if (zeroStockSizes > 0) {
            riskType = InventoryRiskType.SIZE_GAP;
            riskLevel = InventoryRiskLevel.HIGH;
            score = clamp(70 + (int) (zeroStockSizes * 10) + (totalUnits <= lowStockThreshold ? 12 : 0) + (cardActive ? 6 : -8));
            reasonSummary = "Some tracked sizes are completely unavailable, creating conversion gaps even though the product still has stock.";
            suggestedAction = "Restock missing sizes first and avoid pushing traffic that will hit unavailable variants.";
        } else if (lowStockSizes > 0 || totalUnits <= lowStockThreshold) {
            riskType = InventoryRiskType.LOW_STOCK;
            riskLevel = totalUnits <= lowStockThreshold ? InventoryRiskLevel.HIGH : InventoryRiskLevel.MEDIUM;
            score = clamp(38 + (int) (lowStockSizes * 9) + (totalUnits <= lowStockThreshold ? 12 : 0) + (cardActive ? 4 : -8));
            reasonSummary = "Stock is getting thin relative to the tracked size footprint, which raises stockout risk if demand increases.";
            suggestedAction = "Plan replenishment now and treat promotion carefully until more coverage is available.";
        } else {
            return null;
        }

        Map<String, Object> signals = new LinkedHashMap<>();
        signals.put("trackedSizes", trackedSizes);
        signals.put("totalUnits", totalUnits);
        signals.put("zeroStockSizes", zeroStockSizes);
        signals.put("lowStockSizes", lowStockSizes);
        signals.put("lowStockThresholdUsed", lowStockThreshold);

        return new InventoryRiskResponse(
                signal.getCardId(),
                signal.getNmId(),
                signal.getProductTitle(),
                cardActive,
                riskType,
                riskLevel,
                score,
                reasonSummary,
                suggestedAction,
                formatTimestamp(signal.getLastSyncedAt()),
                signals
        );
    }

    private Comparator<InventoryRiskResponse> comparatorFor(InventoryRiskSort sort) {
        if (sort == InventoryRiskSort.UPDATED_DESC) {
            return Comparator
                    .comparing(InventoryRiskResponse::lastSyncedAt, Comparator.nullsLast(Comparator.reverseOrder()))
                    .thenComparing((left, right) -> Integer.compare(right.score(), left.score()))
                    .thenComparing(InventoryRiskResponse::nmId);
        }

        return (left, right) -> {
            int scoreCompare = Integer.compare(right.score(), left.score());
            if (scoreCompare != 0) {
                return scoreCompare;
            }

            int syncedCompare = Comparator.nullsLast(String::compareTo).reversed()
                    .compare(left.lastSyncedAt(), right.lastSyncedAt());
            if (syncedCompare != 0) {
                return syncedCompare;
            }

            return Long.compare(left.nmId(), right.nmId());
        };
    }

    private long safeLong(Long value) {
        return value == null ? 0 : value;
    }

    private int clamp(int score) {
        return Math.max(0, Math.min(score, 100));
    }

    private String formatTimestamp(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Instant instant) {
            return instant.toString();
        }
        if (value instanceof OffsetDateTime offsetDateTime) {
            return offsetDateTime.toInstant().toString();
        }
        return value.toString();
    }

    public int lowStockThreshold() {
        return controlPlaneService.inventoryLowStockThreshold(LOW_STOCK_THRESHOLD);
    }
}
