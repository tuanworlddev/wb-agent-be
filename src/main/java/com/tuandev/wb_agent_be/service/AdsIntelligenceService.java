package com.tuandev.wb_agent_be.service;

import com.tuandev.wb_agent_be.domain.dto.ads.AdsIntelligenceListResponse;
import com.tuandev.wb_agent_be.domain.dto.ads.AdsIntelligenceResponse;
import com.tuandev.wb_agent_be.domain.dto.ads.AdsIntelligenceSort;
import com.tuandev.wb_agent_be.domain.entity.AdsCandidateType;
import com.tuandev.wb_agent_be.domain.entity.AdsReadinessLevel;
import com.tuandev.wb_agent_be.domain.entity.WbAdsIntelligenceEntity;
import com.tuandev.wb_agent_be.domain.entity.WbAnalyticsProductSnapshotEntity;
import com.tuandev.wb_agent_be.domain.entity.WbCardEntity;
import com.tuandev.wb_agent_be.domain.entity.WbShopEntity;
import com.tuandev.wb_agent_be.domain.repository.WbAdsIntelligenceRepository;
import com.tuandev.wb_agent_be.domain.repository.WbAnalyticsProductSnapshotRepository;
import com.tuandev.wb_agent_be.domain.repository.WbCardRepository;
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
public class AdsIntelligenceService {

    static final int LOW_STOCK_THRESHOLD = 5;
    private static final int HEALTHY_STOCK_THRESHOLD = 8;
    private static final int READY_OPEN_THRESHOLD = 25;
    private static final int WEAK_CONVERSION_OPEN_THRESHOLD = 50;

    private final ShopService shopService;
    private final SeoOpportunityService seoOpportunityService;
    private final WbCardRepository cardRepository;
    private final WbAnalyticsProductSnapshotRepository snapshotRepository;
    private final WbAdsIntelligenceRepository adsIntelligenceRepository;

    @Transactional
    public AdsIntelligenceListResponse listIntelligence(Long userId,
                                                        Long shopId,
                                                        AdsCandidateType candidateType,
                                                        Integer minScore,
                                                        Boolean activeOnly,
                                                        AdsIntelligenceSort sort,
                                                        int page,
                                                        int size) {
        WbShopEntity shop = shopService.getOwnedShopOrThrow(userId, shopId);
        refreshCurrentState(shop);

        int normalizedPage = Math.max(page, 0);
        int normalizedSize = Math.min(Math.max(size, 1), 100);
        AdsIntelligenceSort normalizedSort = sort == null ? AdsIntelligenceSort.SCORE_DESC : sort;

        Page<WbAdsIntelligenceEntity> result = adsIntelligenceRepository.findFilteredByShopId(
                shopId,
                candidateType,
                minScore,
                activeOnly,
                PageRequest.of(normalizedPage, normalizedSize, sortFor(normalizedSort))
        );

        return new AdsIntelligenceListResponse(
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
        seoOpportunityService.refreshCurrentOpportunities(shop);

        Long shopId = shop.getShopId();
        AnalyticsWindow window = resolveWindow(shopId);
        List<WbAdsIntelligenceRepository.AdsSignalProjection> signals = adsIntelligenceRepository.findAdsSignalsByShopId(
                shopId,
                window.selectedStartDate(),
                window.selectedEndDate(),
                window.historyStartDate(),
                window.historyEndDate()
        );

        Map<Long, WbAdsIntelligenceEntity> existingByNmId = adsIntelligenceRepository.findAllByShop_ShopId(shopId).stream()
                .collect(Collectors.toMap(WbAdsIntelligenceEntity::getNmId, entity -> entity, (left, right) -> left, LinkedHashMap::new));

        OffsetDateTime now = OffsetDateTime.now();
        List<WbAdsIntelligenceEntity> toSave = new ArrayList<>();
        Set<Long> seenNmIds = new java.util.HashSet<>();

        for (WbAdsIntelligenceRepository.AdsSignalProjection signal : signals) {
            ComputedAdsIntelligence computed = compute(signal);
            seenNmIds.add(signal.getNmId());

            WbAdsIntelligenceEntity entity = existingByNmId.getOrDefault(signal.getNmId(), new WbAdsIntelligenceEntity());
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
            entity.setCandidateType(computed.candidateType());
            entity.setReadinessLevel(computed.readinessLevel());
            entity.setScore(computed.score());
            entity.setReasonSummary(computed.reasonSummary());
            entity.setSuggestedAction(computed.suggestedAction());
            entity.setSupportingSignals(computed.supportingSignals());
            entity.setSelectedStartDate(signal.getSelectedStartDate());
            entity.setSelectedEndDate(signal.getSelectedEndDate());
            entity.setUpdatedAt(now);
            toSave.add(entity);
        }

        List<WbAdsIntelligenceEntity> stale = existingByNmId.entrySet().stream()
                .filter(entry -> !seenNmIds.contains(entry.getKey()))
                .map(Map.Entry::getValue)
                .toList();

        adsIntelligenceRepository.saveAll(toSave);
        if (!stale.isEmpty()) {
            adsIntelligenceRepository.deleteAll(stale);
        }
    }

    private AnalyticsWindow resolveWindow(Long shopId) {
        return snapshotRepository.findTopByShop_ShopIdOrderBySelectedEndDateDescIdDesc(shopId)
                .map(snapshot -> {
                    LocalDate selectedEndDate = snapshot.getSelectedEndDate();
                    LocalDate historyStartDate = selectedEndDate == null ? null : selectedEndDate.minusDays(6);
                    return new AnalyticsWindow(
                            snapshot.getSelectedStartDate(),
                            snapshot.getSelectedEndDate(),
                            historyStartDate,
                            selectedEndDate
                    );
                })
                .orElseGet(() -> new AnalyticsWindow(null, null, null, null));
    }

    private ComputedAdsIntelligence compute(WbAdsIntelligenceRepository.AdsSignalProjection signal) {
        boolean cardActive = Boolean.TRUE.equals(signal.getCardActive());
        long totalUnits = safeLong(signal.getTotalUnits());
        boolean zeroStock = totalUnits <= 0;
        boolean lowStock = totalUnits > 0 && totalUnits <= LOW_STOCK_THRESHOLD;
        boolean healthyStock = totalUnits >= HEALTHY_STOCK_THRESHOLD;

        long openCount = safeLong(signal.getSelectedOpenCount());
        long cartCount = safeLong(signal.getSelectedCartCount());
        long orderCount = safeLong(signal.getSelectedOrderCount());
        long buyoutCount = safeLong(signal.getSelectedBuyoutCount());
        int addToCartPercent = safeInt(signal.getSelectedAddToCartPercent());
        int cartToOrderPercent = safeInt(signal.getSelectedCartToOrderPercent());
        int buyoutPercent = safeInt(signal.getSelectedBuyoutPercent());
        int trendOpenDynamic = safeInt(signal.getComparisonOpenCountDynamic());
        int trendOrderDynamic = safeInt(signal.getComparisonOrderCountDynamic());
        long recentOpenCount = safeLong(signal.getRecentOpenCount());
        long recentOrderCount = safeLong(signal.getRecentOrderCount());

        int seoMaxScore = safeInt(signal.getSeoMaxScore());
        int seoWeakListingScore = safeInt(signal.getSeoWeakListingScore());
        int seoLowMediaScore = safeInt(signal.getSeoLowMediaScore());
        int seoHighTrafficLowConversionScore = safeInt(signal.getSeoHighTrafficLowConversionScore());

        boolean severeListingBlocker = Math.max(seoWeakListingScore, seoLowMediaScore) >= 60;
        boolean strongConversion = addToCartPercent >= 10
                && cartToOrderPercent >= 25
                && (buyoutPercent == 0 || buyoutPercent >= 70);
        boolean moderateConversion = addToCartPercent >= 7
                && cartToOrderPercent >= 15
                && (buyoutPercent == 0 || buyoutPercent >= 55);
        boolean weakConversion = (openCount >= WEAK_CONVERSION_OPEN_THRESHOLD
                && ((addToCartPercent > 0 && addToCartPercent < 7)
                || (cartToOrderPercent > 0 && cartToOrderPercent < 15)
                || (buyoutPercent > 0 && buyoutPercent < 50)))
                || seoHighTrafficLowConversionScore >= 60;
        boolean positiveTrend = trendOpenDynamic >= 15
                || trendOrderDynamic >= 10
                || recentOpenCount >= 25
                || recentOrderCount >= 2;

        int score = clamp(45
                + (cardActive ? 12 : -35)
                + stockScore(totalUnits)
                + demandScore(openCount, recentOpenCount)
                + conversionScore(addToCartPercent, cartToOrderPercent, buyoutPercent)
                + (positiveTrend ? 12 : 0)
                - Math.min(20, Math.max(seoWeakListingScore, seoLowMediaScore) / 4)
                - Math.min(15, seoHighTrafficLowConversionScore / 5));

        AdsCandidateType candidateType;
        AdsReadinessLevel readinessLevel;
        String reasonSummary;
        String suggestedAction;

        if (!cardActive) {
            candidateType = AdsCandidateType.FIX_LISTING_BEFORE_ADS;
            readinessLevel = AdsReadinessLevel.BLOCKED;
            score = Math.min(score, 25);
            reasonSummary = "Card is inactive, so advertising would be wasted until the listing is active again.";
            suggestedAction = "Reactivate the card and verify the listing before spending on ads.";
        } else if (zeroStock || lowStock) {
            candidateType = AdsCandidateType.DO_NOT_PROMOTE_LOW_STOCK;
            readinessLevel = AdsReadinessLevel.BLOCKED;
            score = Math.min(score, zeroStock ? 10 : 30);
            reasonSummary = "Stock is too low for paid traffic: units=%d, opens=%d, orders=%d.".formatted(totalUnits, openCount, orderCount);
            suggestedAction = "Replenish inventory first, then reassess promotion readiness.";
        } else if (severeListingBlocker) {
            candidateType = AdsCandidateType.FIX_LISTING_BEFORE_ADS;
            readinessLevel = AdsReadinessLevel.BLOCKED;
            score = Math.min(score, 40);
            reasonSummary = "Listing quality is still weak for ads, driven by current SEO blockers with severity %d.".formatted(Math.max(seoWeakListingScore, seoLowMediaScore));
            suggestedAction = "Improve title, media, and listing depth before scaling traffic.";
        } else if (weakConversion) {
            candidateType = AdsCandidateType.DO_NOT_PROMOTE_WEAK_CONVERSION;
            readinessLevel = AdsReadinessLevel.BLOCKED;
            score = Math.min(score, 45);
            reasonSummary = "Traffic exists but conversion is not ready for efficient ads: opens=%d, addToCart=%d%%, cartToOrder=%d%%.".formatted(openCount, addToCartPercent, cartToOrderPercent);
            suggestedAction = "Fix conversion blockers and listing clarity before adding paid traffic.";
        } else if (healthyStock && strongConversion && openCount >= READY_OPEN_THRESHOLD) {
            candidateType = AdsCandidateType.READY_TO_PROMOTE;
            readinessLevel = AdsReadinessLevel.HIGH;
            score = Math.max(score, 80);
            reasonSummary = "Product has healthy stock and strong funnel quality for promotion: stock=%d, opens=%d, cartToOrder=%d%%.".formatted(totalUnits, openCount, cartToOrderPercent);
            suggestedAction = "Promote this product now and monitor conversion efficiency as spend scales.";
        } else if (healthyStock && positiveTrend && moderateConversion) {
            candidateType = AdsCandidateType.SEASONAL_TEST_CANDIDATE;
            readinessLevel = AdsReadinessLevel.MEDIUM;
            score = Math.max(score, 65);
            reasonSummary = "Trend signals are improving and stock is available, making this a good controlled ad test candidate.";
            suggestedAction = "Run a small seasonal test campaign and validate conversion before scaling.";
        } else {
            candidateType = AdsCandidateType.WARM_UP_CANDIDATE;
            readinessLevel = score >= 55 ? AdsReadinessLevel.MEDIUM : AdsReadinessLevel.LOW;
            score = Math.max(score, 40);
            reasonSummary = "Product is not blocked, but it still needs more proof before aggressive promotion.";
            suggestedAction = "Warm up carefully with limited promotion while monitoring stock and funnel movement.";
        }

        return new ComputedAdsIntelligence(
                candidateType,
                readinessLevel,
                score,
                reasonSummary,
                suggestedAction,
                supportingSignals(signal, totalUnits, openCount, cartCount, orderCount, buyoutCount,
                        addToCartPercent, cartToOrderPercent, buyoutPercent, trendOpenDynamic, trendOrderDynamic,
                        recentOpenCount, recentOrderCount, seoMaxScore, seoWeakListingScore, seoLowMediaScore, seoHighTrafficLowConversionScore)
        );
    }

    private AdsIntelligenceResponse toResponse(WbAdsIntelligenceEntity entity) {
        return new AdsIntelligenceResponse(
                entity.getId(),
                entity.getCard().getId(),
                entity.getNmId(),
                entity.getProductTitle(),
                Boolean.TRUE.equals(entity.getCardActive()),
                entity.getCandidateType(),
                entity.getReadinessLevel(),
                entity.getScore(),
                entity.getReasonSummary(),
                entity.getSuggestedAction(),
                entity.getSupportingSignals(),
                entity.getCreatedAt().toString(),
                entity.getUpdatedAt().toString()
        );
    }

    private Sort sortFor(AdsIntelligenceSort sort) {
        return switch (sort) {
            case CREATED_AT_DESC -> Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("score"), Sort.Order.desc("id"));
            case UPDATED_AT_DESC -> Sort.by(Sort.Order.desc("updatedAt"), Sort.Order.desc("score"), Sort.Order.desc("id"));
            case SCORE_DESC -> Sort.by(Sort.Order.desc("score"), Sort.Order.desc("updatedAt"), Sort.Order.desc("id"));
        };
    }

    private int stockScore(long totalUnits) {
        if (totalUnits <= 0) {
            return -45;
        }
        if (totalUnits <= LOW_STOCK_THRESHOLD) {
            return -25;
        }
        if (totalUnits >= 20) {
            return 12;
        }
        if (totalUnits >= HEALTHY_STOCK_THRESHOLD) {
            return 8;
        }
        return 3;
    }

    private int demandScore(long openCount, long recentOpenCount) {
        int score = 0;
        if (openCount >= 120) {
            score += 15;
        } else if (openCount >= 60) {
            score += 10;
        } else if (openCount >= 20) {
            score += 5;
        }
        if (recentOpenCount >= 30) {
            score += 5;
        } else if (recentOpenCount >= 10) {
            score += 2;
        }
        return score;
    }

    private int conversionScore(int addToCartPercent, int cartToOrderPercent, int buyoutPercent) {
        int score = 0;
        if (addToCartPercent >= 12) {
            score += 8;
        } else if (addToCartPercent >= 8) {
            score += 4;
        } else if (addToCartPercent > 0 && addToCartPercent < 5) {
            score -= 10;
        }

        if (cartToOrderPercent >= 30) {
            score += 8;
        } else if (cartToOrderPercent >= 20) {
            score += 4;
        } else if (cartToOrderPercent > 0 && cartToOrderPercent < 10) {
            score -= 10;
        }

        if (buyoutPercent >= 80) {
            score += 5;
        } else if (buyoutPercent > 0 && buyoutPercent < 50) {
            score -= 6;
        }
        return score;
    }

    private Map<String, Object> supportingSignals(WbAdsIntelligenceRepository.AdsSignalProjection signal,
                                                  long totalUnits,
                                                  long openCount,
                                                  long cartCount,
                                                  long orderCount,
                                                  long buyoutCount,
                                                  int addToCartPercent,
                                                  int cartToOrderPercent,
                                                  int buyoutPercent,
                                                  int trendOpenDynamic,
                                                  int trendOrderDynamic,
                                                  long recentOpenCount,
                                                  long recentOrderCount,
                                                  int seoMaxScore,
                                                  int seoWeakListingScore,
                                                  int seoLowMediaScore,
                                                  int seoHighTrafficLowConversionScore) {
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("selectedWindowStart", signal.getSelectedStartDate() == null ? null : signal.getSelectedStartDate().toString());
        values.put("selectedWindowEnd", signal.getSelectedEndDate() == null ? null : signal.getSelectedEndDate().toString());
        values.put("currency", signal.getCurrency());
        values.put("cardActive", Boolean.TRUE.equals(signal.getCardActive()));
        values.put("totalUnits", totalUnits);
        values.put("selectedOpenCount", openCount);
        values.put("selectedCartCount", cartCount);
        values.put("selectedOrderCount", orderCount);
        values.put("selectedBuyoutCount", buyoutCount);
        values.put("selectedAddToCartPercent", addToCartPercent);
        values.put("selectedCartToOrderPercent", cartToOrderPercent);
        values.put("selectedBuyoutPercent", buyoutPercent);
        values.put("trendOpenDynamic", trendOpenDynamic);
        values.put("trendOrderDynamic", trendOrderDynamic);
        values.put("recentOpenCount", recentOpenCount);
        values.put("recentOrderCount", recentOrderCount);
        values.put("seoMaxScore", seoMaxScore);
        values.put("seoWeakListingScore", seoWeakListingScore);
        values.put("seoLowMediaScore", seoLowMediaScore);
        values.put("seoHighTrafficLowConversionScore", seoHighTrafficLowConversionScore);
        return values;
    }

    private int safeInt(Number value) {
        return value == null ? 0 : value.intValue();
    }

    private long safeLong(Number value) {
        return value == null ? 0L : value.longValue();
    }

    private int clamp(int value) {
        return Math.max(0, Math.min(value, 100));
    }

    private record AnalyticsWindow(LocalDate selectedStartDate,
                                   LocalDate selectedEndDate,
                                   LocalDate historyStartDate,
                                   LocalDate historyEndDate) {
    }

    private record ComputedAdsIntelligence(AdsCandidateType candidateType,
                                           AdsReadinessLevel readinessLevel,
                                           int score,
                                           String reasonSummary,
                                           String suggestedAction,
                                           Map<String, Object> supportingSignals) {
    }
}
