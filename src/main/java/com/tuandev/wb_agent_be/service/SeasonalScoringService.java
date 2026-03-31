package com.tuandev.wb_agent_be.service;

import com.tuandev.wb_agent_be.domain.dto.seasonal.SeasonalOpportunityListResponse;
import com.tuandev.wb_agent_be.domain.dto.seasonal.SeasonalOpportunityResponse;
import com.tuandev.wb_agent_be.domain.dto.seasonal.SeasonalOpportunitySort;
import com.tuandev.wb_agent_be.domain.entity.SeasonalOpportunityType;
import com.tuandev.wb_agent_be.domain.entity.SeasonalTrendDirection;
import com.tuandev.wb_agent_be.domain.entity.WbAnalyticsProductSnapshotEntity;
import com.tuandev.wb_agent_be.domain.entity.WbCardEntity;
import com.tuandev.wb_agent_be.domain.entity.WbSeasonalOpportunityEntity;
import com.tuandev.wb_agent_be.domain.entity.WbShopEntity;
import com.tuandev.wb_agent_be.domain.repository.WbAnalyticsProductSnapshotRepository;
import com.tuandev.wb_agent_be.domain.repository.WbCardRepository;
import com.tuandev.wb_agent_be.domain.repository.WbSeasonalOpportunityRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class SeasonalScoringService {

    static final int LOW_STOCK_THRESHOLD = 5;
    private static final int HEALTHY_STOCK_THRESHOLD = 8;
    private static final int IN_SEASON_OPEN_THRESHOLD = 35;
    private static final int PRE_SEASON_OPEN_THRESHOLD = 15;
    private static final int LOW_ADD_TO_CART_THRESHOLD = 7;
    private static final int LOW_CART_TO_ORDER_THRESHOLD = 15;
    private static final int MIN_TREND_SIGNAL_WEIGHT = 15;
    private static final int MIN_TREND_ORDER_SIGNAL = 1;

    private final ShopService shopService;
    private final AdsIntelligenceService adsIntelligenceService;
    private final WbCardRepository cardRepository;
    private final WbAnalyticsProductSnapshotRepository snapshotRepository;
    private final WbSeasonalOpportunityRepository seasonalOpportunityRepository;

    @Transactional
    public SeasonalOpportunityListResponse listOpportunities(Long userId,
                                                             Long shopId,
                                                             SeasonalOpportunityType type,
                                                             Integer minScore,
                                                             SeasonalTrendDirection trendDirection,
                                                             Boolean activeOnly,
                                                             SeasonalOpportunitySort sort,
                                                             int page,
                                                             int size) {
        WbShopEntity shop = shopService.getOwnedShopOrThrow(userId, shopId);
        refreshCurrentState(shop);

        int normalizedPage = Math.max(page, 0);
        int normalizedSize = Math.min(Math.max(size, 1), 100);
        SeasonalOpportunitySort normalizedSort = sort == null ? SeasonalOpportunitySort.SCORE_DESC : sort;

        Page<WbSeasonalOpportunityEntity> result = seasonalOpportunityRepository.findFilteredByShopId(
                shopId,
                type,
                minScore,
                trendDirection,
                activeOnly,
                PageRequest.of(normalizedPage, normalizedSize, sortFor(normalizedSort))
        );

        return new SeasonalOpportunityListResponse(
                result.getContent().stream().map(this::toResponse).toList(),
                result.getNumber(),
                result.getSize(),
                result.getTotalElements(),
                result.getTotalPages(),
                normalizedSort
        );
    }

    @Transactional
    void refreshCurrentState(WbShopEntity shop) {
        adsIntelligenceService.refreshCurrentState(shop);

        Long shopId = shop.getShopId();
        AnalyticsWindow window = resolveWindow(shopId);
        List<WbSeasonalOpportunityRepository.SeasonalSignalProjection> signals = seasonalOpportunityRepository.findSeasonalSignalsByShopId(
                shopId,
                window.selectedStartDate(),
                window.selectedEndDate(),
                window.historyStartDate(),
                window.historyMidDate(),
                window.secondHalfStartDate(),
                window.historyEndDate()
        );

        Map<Long, WbSeasonalOpportunityEntity> existingByNmId = seasonalOpportunityRepository.findAllByShop_ShopId(shopId).stream()
                .collect(Collectors.toMap(WbSeasonalOpportunityEntity::getNmId, entity -> entity, (left, right) -> left, LinkedHashMap::new));

        OffsetDateTime now = OffsetDateTime.now();
        List<WbSeasonalOpportunityEntity> toSave = new ArrayList<>();
        Set<Long> seenNmIds = new java.util.HashSet<>();

        for (WbSeasonalOpportunityRepository.SeasonalSignalProjection signal : signals) {
            ComputedSeasonalOpportunity computed = compute(signal);
            seenNmIds.add(signal.getNmId());

            WbSeasonalOpportunityEntity entity = existingByNmId.getOrDefault(signal.getNmId(), new WbSeasonalOpportunityEntity());
            boolean isNew = entity.getId() == null;
            if (isNew) {
                entity.setShop(shop);
                WbCardEntity cardReference = cardRepository.getReferenceById(signal.getCardId());
                entity.setCard(cardReference);
                entity.setNmId(signal.getNmId());
                entity.setCreatedAt(now);
            }

            entity.setProductTitle(signal.getProductTitle());
            entity.setCardActive(Boolean.TRUE.equals(signal.getCardActive()));
            entity.setSeasonalType(computed.type());
            entity.setTrendDirection(computed.trendDirection());
            entity.setScore(computed.score());
            entity.setReasonSummary(computed.reasonSummary());
            entity.setSuggestedAction(computed.suggestedAction());
            entity.setSupportingSignals(computed.supportingSignals());
            entity.setSelectedStartDate(signal.getSelectedStartDate());
            entity.setSelectedEndDate(signal.getSelectedEndDate());
            entity.setUpdatedAt(now);
            toSave.add(entity);
        }

        List<WbSeasonalOpportunityEntity> stale = existingByNmId.entrySet().stream()
                .filter(entry -> !seenNmIds.contains(entry.getKey()))
                .map(Map.Entry::getValue)
                .toList();

        seasonalOpportunityRepository.saveAll(toSave);
        if (!stale.isEmpty()) {
            seasonalOpportunityRepository.deleteAll(stale);
        }
    }

    private AnalyticsWindow resolveWindow(Long shopId) {
        return snapshotRepository.findTopByShop_ShopIdOrderBySelectedEndDateDescIdDesc(shopId)
                .map(snapshot -> {
                    LocalDate selectedEndDate = snapshot.getSelectedEndDate();
                    if (selectedEndDate == null) {
                        return new AnalyticsWindow(snapshot.getSelectedStartDate(), null, null, null, null, null);
                    }
                    LocalDate historyStartDate = selectedEndDate.minusDays(6);
                    LocalDate historyMidDate = historyStartDate.plusDays(2);
                    LocalDate secondHalfStartDate = historyMidDate.plusDays(1);
                    return new AnalyticsWindow(
                            snapshot.getSelectedStartDate(),
                            selectedEndDate,
                            historyStartDate,
                            historyMidDate,
                            secondHalfStartDate,
                            selectedEndDate
                    );
                })
                .orElseGet(() -> new AnalyticsWindow(null, null, null, null, null, null));
    }

    private ComputedSeasonalOpportunity compute(WbSeasonalOpportunityRepository.SeasonalSignalProjection signal) {
        boolean cardActive = Boolean.TRUE.equals(signal.getCardActive());
        long totalUnits = safeLong(signal.getTotalUnits());
        long selectedOpenCount = safeLong(signal.getSelectedOpenCount());
        long selectedCartCount = safeLong(signal.getSelectedCartCount());
        long selectedOrderCount = safeLong(signal.getSelectedOrderCount());
        int addToCartPercent = safeInt(signal.getSelectedAddToCartPercent());
        int cartToOrderPercent = safeInt(signal.getSelectedCartToOrderPercent());
        int comparisonOpenDynamic = safeInt(signal.getComparisonOpenCountDynamic());
        int comparisonOrderDynamic = safeInt(signal.getComparisonOrderCountDynamic());
        long firstHalfOpenCount = safeLong(signal.getFirstHalfOpenCount());
        long lastHalfOpenCount = safeLong(signal.getLastHalfOpenCount());
        long firstHalfOrderCount = safeLong(signal.getFirstHalfOrderCount());
        long lastHalfOrderCount = safeLong(signal.getLastHalfOrderCount());
        String adsCandidateType = signal.getAdsCandidateType();
        int adsScore = safeInt(signal.getAdsScore());

        double firstHalfWeighted = firstHalfOpenCount + (firstHalfOrderCount * 10.0);
        double lastHalfWeighted = lastHalfOpenCount + (lastHalfOrderCount * 10.0);
        int trendSlopePercent = computeTrendSlopePercent(firstHalfWeighted, lastHalfWeighted);
        SeasonalTrendDirection trendDirection = determineTrendDirection(
                trendSlopePercent,
                comparisonOpenDynamic,
                comparisonOrderDynamic,
                firstHalfWeighted,
                lastHalfWeighted,
                selectedOpenCount,
                selectedOrderCount,
                lastHalfOrderCount
        );

        boolean stockRisk = totalUnits <= LOW_STOCK_THRESHOLD
                || (selectedOrderCount > 0 && totalUnits <= selectedOrderCount * 2)
                || "DO_NOT_PROMOTE_LOW_STOCK".equals(adsCandidateType);
        boolean weakConversion = (selectedOpenCount >= IN_SEASON_OPEN_THRESHOLD
                && ((addToCartPercent > 0 && addToCartPercent < LOW_ADD_TO_CART_THRESHOLD)
                || (cartToOrderPercent > 0 && cartToOrderPercent < LOW_CART_TO_ORDER_THRESHOLD)))
                || "DO_NOT_PROMOTE_WEAK_CONVERSION".equals(adsCandidateType);
        boolean strongDemand = selectedOpenCount >= IN_SEASON_OPEN_THRESHOLD
                || lastHalfOpenCount >= IN_SEASON_OPEN_THRESHOLD
                || selectedOrderCount >= 3
                || lastHalfOrderCount >= 2;
        boolean risingSignal = trendDirection == SeasonalTrendDirection.RISING
                || comparisonOpenDynamic >= 12
                || comparisonOrderDynamic >= 10;
        boolean fallingSignal = trendDirection == SeasonalTrendDirection.FALLING
                || comparisonOpenDynamic <= -12
                || comparisonOrderDynamic <= -10;

        boolean inSeason = cardActive
                && strongDemand
                && risingSignal
                && lastHalfWeighted >= firstHalfWeighted;
        boolean preSeasonWarmup = cardActive
                && !inSeason
                && risingSignal
                && (selectedOpenCount >= PRE_SEASON_OPEN_THRESHOLD
                || lastHalfOpenCount >= PRE_SEASON_OPEN_THRESHOLD
                || lastHalfOrderCount >= 1);
        boolean postSeason = fallingSignal
                && (comparisonOpenDynamic <= -10
                || comparisonOrderDynamic <= -8
                || lastHalfWeighted < firstHalfWeighted);

        int score = clamp(35
                + (cardActive ? 10 : -30)
                + demandScore(selectedOpenCount, selectedOrderCount, lastHalfOpenCount, lastHalfOrderCount)
                + comparisonScore(comparisonOpenDynamic, comparisonOrderDynamic)
                + trendScore(trendSlopePercent)
                + stockScore(totalUnits, stockRisk)
                + conversionScore(addToCartPercent, cartToOrderPercent, weakConversion)
                + adsBoost(adsCandidateType, adsScore));

        SeasonalOpportunityType type;
        String reasonSummary;
        String suggestedAction;

        if (!cardActive) {
            type = SeasonalOpportunityType.NO_CLEAR_SIGNAL;
            score = Math.min(score, 20);
            reasonSummary = "Card is inactive, so seasonal demand cannot be converted safely yet.";
            suggestedAction = "Reactivate the card before treating it as a seasonal opportunity.";
        } else if ((inSeason || preSeasonWarmup) && stockRisk) {
            type = SeasonalOpportunityType.IN_SEASON_BUT_STOCK_RISK;
            score = Math.max(score, 75);
            reasonSummary = "Seasonal momentum is present, but stock is too thin: units=%d, recentOrders=%d, trend=%s."
                    .formatted(totalUnits, lastHalfOrderCount, trendDirection);
            suggestedAction = "Replenish stock before pushing seasonal demand harder.";
        } else if (inSeason && weakConversion) {
            type = SeasonalOpportunityType.IN_SEASON_BUT_WEAK_CONVERSION;
            score = Math.max(score, 70);
            reasonSummary = "Demand is seasonal and active, but conversion is lagging: opens=%d, addToCart=%d%%, cartToOrder=%d%%."
                    .formatted(selectedOpenCount, addToCartPercent, cartToOrderPercent);
            suggestedAction = "Improve listing conversion before increasing seasonal promotion.";
        } else if (inSeason) {
            type = SeasonalOpportunityType.IN_SEASON_PUSH;
            score = Math.max(score, 80);
            reasonSummary = "Product is in season now with real demand growth and enough stock to push safely.";
            suggestedAction = "Push this product while the seasonal signal is active and monitor sell-through closely.";
        } else if (preSeasonWarmup) {
            type = SeasonalOpportunityType.PRE_SEASON_WARMUP;
            score = Math.max(score, 60);
            reasonSummary = "Trend is rising ahead of a stronger seasonal window: recentDemand=%d/%d, slope=%d%%."
                    .formatted(lastHalfOpenCount, lastHalfOrderCount, trendSlopePercent);
            suggestedAction = "Warm the listing up now with lighter promotion and merchandising improvements.";
        } else if (postSeason) {
            type = SeasonalOpportunityType.POST_SEASON_DEPRIORITIZE;
            score = Math.min(Math.max(score, 30), 55);
            reasonSummary = "Seasonal demand is cooling off relative to the earlier part of the window.";
            suggestedAction = "Deprioritize this product and reallocate attention to stronger seasonal movers.";
        } else {
            type = SeasonalOpportunityType.NO_CLEAR_SIGNAL;
            score = Math.min(Math.max(score, 20), 50);
            reasonSummary = "Current history and snapshot data do not show a clear seasonal pattern yet.";
            suggestedAction = "Keep monitoring the trend and avoid treating this as a seasonal priority for now.";
        }

        return new ComputedSeasonalOpportunity(
                type,
                trendDirection,
                score,
                reasonSummary,
                suggestedAction,
                supportingSignals(signal, totalUnits, selectedOpenCount, selectedCartCount, selectedOrderCount,
                        addToCartPercent, cartToOrderPercent, firstHalfOpenCount, lastHalfOpenCount,
                        firstHalfOrderCount, lastHalfOrderCount, comparisonOpenDynamic, comparisonOrderDynamic,
                        trendSlopePercent)
        );
    }

    private SeasonalTrendDirection determineTrendDirection(int trendSlopePercent,
                                                           int comparisonOpenDynamic,
                                                           int comparisonOrderDynamic,
                                                           double firstHalfWeighted,
                                                           double lastHalfWeighted,
                                                           long selectedOpenCount,
                                                           long selectedOrderCount,
                                                           long lastHalfOrderCount) {
        boolean lowSignalVolume = Math.max(firstHalfWeighted, lastHalfWeighted) < MIN_TREND_SIGNAL_WEIGHT
                && selectedOpenCount < PRE_SEASON_OPEN_THRESHOLD
                && selectedOrderCount < MIN_TREND_ORDER_SIGNAL
                && lastHalfOrderCount < MIN_TREND_ORDER_SIGNAL
                && Math.abs(comparisonOpenDynamic) < 10
                && Math.abs(comparisonOrderDynamic) < 5;
        if (lowSignalVolume) {
            return SeasonalTrendDirection.FLAT;
        }
        if (trendSlopePercent >= 15 || comparisonOpenDynamic >= 15 || comparisonOrderDynamic >= 10) {
            return SeasonalTrendDirection.RISING;
        }
        if (trendSlopePercent <= -15 || comparisonOpenDynamic <= -15 || comparisonOrderDynamic <= -10) {
            return SeasonalTrendDirection.FALLING;
        }
        return SeasonalTrendDirection.FLAT;
    }

    private int computeTrendSlopePercent(double firstHalfWeighted, double lastHalfWeighted) {
        if (firstHalfWeighted <= 0 && lastHalfWeighted <= 0) {
            return 0;
        }
        if (firstHalfWeighted <= 0) {
            return 100;
        }
        return (int) Math.round(((lastHalfWeighted - firstHalfWeighted) / firstHalfWeighted) * 100.0);
    }

    private int demandScore(long selectedOpenCount,
                            long selectedOrderCount,
                            long lastHalfOpenCount,
                            long lastHalfOrderCount) {
        int score = 0;
        if (selectedOpenCount >= 80) {
            score += 18;
        } else if (selectedOpenCount >= 40) {
            score += 12;
        } else if (selectedOpenCount >= 15) {
            score += 6;
        }
        if (selectedOrderCount >= 5) {
            score += 15;
        } else if (selectedOrderCount >= 2) {
            score += 8;
        } else if (selectedOrderCount >= 1) {
            score += 4;
        }
        if (lastHalfOpenCount >= 30) {
            score += 8;
        } else if (lastHalfOpenCount >= 15) {
            score += 4;
        }
        if (lastHalfOrderCount >= 2) {
            score += 8;
        } else if (lastHalfOrderCount >= 1) {
            score += 4;
        }
        return score;
    }

    private int comparisonScore(int comparisonOpenDynamic, int comparisonOrderDynamic) {
        int score = 0;
        score += Math.max(-10, Math.min(15, comparisonOpenDynamic / 2));
        score += Math.max(-10, Math.min(15, comparisonOrderDynamic));
        return score;
    }

    private int trendScore(int trendSlopePercent) {
        return Math.max(-20, Math.min(18, trendSlopePercent / 2));
    }

    private int stockScore(long totalUnits, boolean stockRisk) {
        if (stockRisk) {
            return totalUnits <= 0 ? -30 : -18;
        }
        if (totalUnits >= 20) {
            return 12;
        }
        if (totalUnits >= HEALTHY_STOCK_THRESHOLD) {
            return 8;
        }
        return 0;
    }

    private int conversionScore(int addToCartPercent, int cartToOrderPercent, boolean weakConversion) {
        if (weakConversion) {
            return -18;
        }
        int score = 0;
        if (addToCartPercent >= 10) {
            score += 8;
        } else if (addToCartPercent >= 7) {
            score += 4;
        }
        if (cartToOrderPercent >= 25) {
            score += 10;
        } else if (cartToOrderPercent >= 15) {
            score += 5;
        }
        return score;
    }

    private int adsBoost(String adsCandidateType, int adsScore) {
        if ("READY_TO_PROMOTE".equals(adsCandidateType)) {
            return 8;
        }
        if ("SEASONAL_TEST_CANDIDATE".equals(adsCandidateType)) {
            return 6;
        }
        if ("DO_NOT_PROMOTE_LOW_STOCK".equals(adsCandidateType) || "DO_NOT_PROMOTE_WEAK_CONVERSION".equals(adsCandidateType)) {
            return -8;
        }
        return Math.max(-5, Math.min(5, (adsScore - 50) / 10));
    }

    private Map<String, Object> supportingSignals(WbSeasonalOpportunityRepository.SeasonalSignalProjection signal,
                                                  long totalUnits,
                                                  long selectedOpenCount,
                                                  long selectedCartCount,
                                                  long selectedOrderCount,
                                                  int addToCartPercent,
                                                  int cartToOrderPercent,
                                                  long firstHalfOpenCount,
                                                  long lastHalfOpenCount,
                                                  long firstHalfOrderCount,
                                                  long lastHalfOrderCount,
                                                  int comparisonOpenDynamic,
                                                  int comparisonOrderDynamic,
                                                  int trendSlopePercent) {
        Map<String, Object> signals = new LinkedHashMap<>();
        signals.put("selectedWindowStart", signal.getSelectedStartDate() == null ? null : signal.getSelectedStartDate().toString());
        signals.put("selectedWindowEnd", signal.getSelectedEndDate() == null ? null : signal.getSelectedEndDate().toString());
        signals.put("currency", signal.getCurrency());
        signals.put("totalUnits", totalUnits);
        signals.put("selectedOpenCount", selectedOpenCount);
        signals.put("selectedCartCount", selectedCartCount);
        signals.put("selectedOrderCount", selectedOrderCount);
        signals.put("selectedAddToCartPercent", addToCartPercent);
        signals.put("selectedCartToOrderPercent", cartToOrderPercent);
        signals.put("comparisonOpenCountDynamic", comparisonOpenDynamic);
        signals.put("comparisonOrderCountDynamic", comparisonOrderDynamic);
        signals.put("firstHalfOpenCount", firstHalfOpenCount);
        signals.put("lastHalfOpenCount", lastHalfOpenCount);
        signals.put("firstHalfOrderCount", firstHalfOrderCount);
        signals.put("lastHalfOrderCount", lastHalfOrderCount);
        signals.put("trendSlopePercent", trendSlopePercent);
        signals.put("adsCandidateType", signal.getAdsCandidateType());
        signals.put("adsScore", safeInt(signal.getAdsScore()));
        signals.put("adsReadinessLevel", signal.getAdsReadinessLevel());
        return signals;
    }

    private SeasonalOpportunityResponse toResponse(WbSeasonalOpportunityEntity entity) {
        return new SeasonalOpportunityResponse(
                entity.getId(),
                entity.getCard().getId(),
                entity.getNmId(),
                entity.getProductTitle(),
                Boolean.TRUE.equals(entity.getCardActive()),
                entity.getSeasonalType(),
                entity.getTrendDirection(),
                entity.getScore(),
                entity.getReasonSummary(),
                entity.getSuggestedAction(),
                entity.getSupportingSignals(),
                entity.getCreatedAt().toString(),
                entity.getUpdatedAt().toString()
        );
    }

    private Sort sortFor(SeasonalOpportunitySort sort) {
        return switch (sort) {
            case CREATED_AT_DESC -> Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"));
            case UPDATED_AT_DESC -> Sort.by(Sort.Order.desc("updatedAt"), Sort.Order.desc("id"));
            case SCORE_DESC -> Sort.by(Sort.Order.desc("score"), Sort.Order.desc("updatedAt"), Sort.Order.asc("id"));
        };
    }

    private int safeInt(Integer value) {
        return value == null ? 0 : value;
    }

    private long safeLong(Long value) {
        return value == null ? 0 : value;
    }

    private int clamp(int value) {
        return Math.max(0, Math.min(100, value));
    }

    private record AnalyticsWindow(LocalDate selectedStartDate,
                                   LocalDate selectedEndDate,
                                   LocalDate historyStartDate,
                                   LocalDate historyMidDate,
                                   LocalDate secondHalfStartDate,
                                   LocalDate historyEndDate) {
    }

    private record ComputedSeasonalOpportunity(SeasonalOpportunityType type,
                                               SeasonalTrendDirection trendDirection,
                                               int score,
                                               String reasonSummary,
                                               String suggestedAction,
                                               Map<String, Object> supportingSignals) {
    }
}
