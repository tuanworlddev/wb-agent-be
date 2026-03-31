package com.tuandev.wb_agent_be.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tuandev.wb_agent_be.domain.dto.seo.SeoOpportunityListResponse;
import com.tuandev.wb_agent_be.domain.dto.seo.SeoOpportunityResponse;
import com.tuandev.wb_agent_be.domain.dto.seo.SeoOpportunitySort;
import com.tuandev.wb_agent_be.domain.entity.SeoOpportunityType;
import com.tuandev.wb_agent_be.domain.entity.WbAnalyticsProductSnapshotEntity;
import com.tuandev.wb_agent_be.domain.entity.WbCardEntity;
import com.tuandev.wb_agent_be.domain.entity.WbSeoOpportunityEntity;
import com.tuandev.wb_agent_be.domain.entity.WbShopEntity;
import com.tuandev.wb_agent_be.domain.repository.WbAnalyticsProductSnapshotRepository;
import com.tuandev.wb_agent_be.domain.repository.WbCardRepository;
import com.tuandev.wb_agent_be.domain.repository.WbSeoOpportunityRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class SeoOpportunityService {

    private static final int DEFAULT_MIN_DESCRIPTION_LENGTH = 80;
    private static final int MIN_STRONG_TITLE_LENGTH = 15;
    private static final int STRONG_OPEN_THRESHOLD = 100;
    private static final int MODERATE_OPEN_THRESHOLD = 30;
    private static final int HIGH_TRAFFIC_THRESHOLD = 50;
    private static final int LOW_ADD_TO_CART_THRESHOLD = 8;
    private static final int LOW_CART_TO_ORDER_THRESHOLD = 20;

    private final ShopService shopService;
    private final WbCardRepository cardRepository;
    private final WbAnalyticsProductSnapshotRepository snapshotRepository;
    private final WbSeoOpportunityRepository seoOpportunityRepository;
    private final ObjectMapper objectMapper;

    @Transactional
    public SeoOpportunityListResponse listOpportunities(Long userId,
                                                        Long shopId,
                                                        SeoOpportunityType type,
                                                        Integer minScore,
                                                        Boolean activeOnly,
                                                        SeoOpportunitySort sort,
                                                        int page,
                                                        int size) {
        WbShopEntity shop = shopService.getOwnedShopOrThrow(userId, shopId);
        refreshCurrentOpportunities(shop);

        int normalizedPage = Math.max(page, 0);
        int normalizedSize = Math.min(Math.max(size, 1), 100);
        SeoOpportunitySort normalizedSort = sort == null ? SeoOpportunitySort.SCORE_DESC : sort;

        Page<WbSeoOpportunityEntity> result = seoOpportunityRepository.findFilteredByShopId(
                shopId,
                type,
                minScore,
                activeOnly,
                PageRequest.of(normalizedPage, normalizedSize, sortFor(normalizedSort))
        );

        return new SeoOpportunityListResponse(
                result.getContent().stream().map(this::toResponse).toList(),
                result.getNumber(),
                result.getSize(),
                result.getTotalElements(),
                result.getTotalPages(),
                normalizedSort
        );
    }

    @Transactional
    void refreshCurrentOpportunities(WbShopEntity shop) {
        Long shopId = shop.getShopId();
        OptionalWindow latestWindow = resolveLatestWindow(shopId);
        List<WbSeoOpportunityRepository.SeoSignalProjection> signals = seoOpportunityRepository.findSeoSignalsByShopId(
                shopId,
                latestWindow.selectedStartDate(),
                latestWindow.selectedEndDate()
        );

        Map<String, WbSeoOpportunityEntity> existingByKey = seoOpportunityRepository.findAllByShop_ShopId(shopId).stream()
                .collect(Collectors.toMap(this::keyOf, opportunity -> opportunity, (left, right) -> left, HashMap::new));

        OffsetDateTime now = OffsetDateTime.now();
        List<WbSeoOpportunityEntity> toSave = new ArrayList<>();
        Set<String> seenKeys = new java.util.HashSet<>();

        for (WbSeoOpportunityRepository.SeoSignalProjection signal : signals) {
            for (ComputedOpportunity computed : computeOpportunities(signal)) {
                String key = keyOf(signal.getNmId(), computed.type());
                seenKeys.add(key);

                WbSeoOpportunityEntity entity = existingByKey.getOrDefault(key, new WbSeoOpportunityEntity());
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
                entity.setOpportunityType(computed.type());
                entity.setScore(computed.score());
                entity.setReasonSummary(computed.reasonSummary());
                entity.setSuggestedOptimizationFocus(computed.suggestedOptimizationFocus());
                entity.setSignals(computed.signals());
                entity.setSelectedStartDate(signal.getSelectedStartDate());
                entity.setSelectedEndDate(signal.getSelectedEndDate());
                entity.setUpdatedAt(now);
                toSave.add(entity);
            }
        }

        List<WbSeoOpportunityEntity> stale = existingByKey.entrySet().stream()
                .filter(entry -> !seenKeys.contains(entry.getKey()))
                .map(Map.Entry::getValue)
                .toList();

        seoOpportunityRepository.saveAll(toSave);
        if (!stale.isEmpty()) {
            seoOpportunityRepository.deleteAll(stale);
        }
    }

    private OptionalWindow resolveLatestWindow(Long shopId) {
        return snapshotRepository.findTopByShop_ShopIdOrderBySelectedEndDateDescIdDesc(shopId)
                .map(snapshot -> new OptionalWindow(snapshot.getSelectedStartDate(), snapshot.getSelectedEndDate()))
                .orElseGet(() -> new OptionalWindow(null, null));
    }

    private List<ComputedOpportunity> computeOpportunities(WbSeoOpportunityRepository.SeoSignalProjection signal) {
        List<ComputedOpportunity> opportunities = new ArrayList<>();

        int titleLength = safeInt(signal.getTitleLength());
        int descriptionLength = safeInt(signal.getDescriptionLength());
        int photoCount = jsonArraySize(signal.getPhotosJson());
        int characteristicCount = jsonArraySize(signal.getCharacteristicsJson());
        long totalUnits = safeLong(signal.getTotalUnits());
        long openCount = safeLong(signal.getSelectedOpenCount());
        long cartCount = safeLong(signal.getSelectedCartCount());
        long orderCount = safeLong(signal.getSelectedOrderCount());
        int addToCartPercent = safeInt(signal.getSelectedAddToCartPercent());
        int cartToOrderPercent = safeInt(signal.getSelectedCartToOrderPercent());
        int comparisonOpenDynamic = safeInt(signal.getComparisonOpenCountDynamic());
        boolean cardActive = Boolean.TRUE.equals(signal.getCardActive());

        int demandBoost = demandBoost(openCount, orderCount, comparisonOpenDynamic);
        int stockBoost = cardActive && totalUnits > 0 ? 10 : 0;

        int metadataWeaknessScore = 0;
        List<String> metadataGaps = new ArrayList<>();
        if (titleLength == 0 || titleLength < MIN_STRONG_TITLE_LENGTH) {
            metadataWeaknessScore += 15;
            metadataGaps.add("title is thin");
        }
        if (descriptionLength == 0) {
            metadataWeaknessScore += 35;
            metadataGaps.add("description is missing");
        } else if (descriptionLength < DEFAULT_MIN_DESCRIPTION_LENGTH) {
            metadataWeaknessScore += 25;
            metadataGaps.add("description is too short");
        }
        if (photoCount == 0) {
            metadataWeaknessScore += 25;
            metadataGaps.add("photos are missing");
        } else if (photoCount < 3) {
            metadataWeaknessScore += 15;
            metadataGaps.add("photo coverage is thin");
        }
        if (characteristicCount == 0) {
            metadataWeaknessScore += 20;
            metadataGaps.add("characteristics are missing");
        } else if (characteristicCount < 3) {
            metadataWeaknessScore += 10;
            metadataGaps.add("characteristics are sparse");
        }

        if (metadataWeaknessScore >= 25 && (demandBoost > 0 || stockBoost > 0 || cardActive)) {
            int score = clamp(metadataWeaknessScore + demandBoost + stockBoost);
            opportunities.add(new ComputedOpportunity(
                    SeoOpportunityType.WEAK_LISTING_METADATA,
                    score,
                    "Listing metadata is underpowered: " + String.join(", ", metadataGaps)
                            + demandSuffix(openCount, orderCount),
                    resolveMetadataFocus(descriptionLength, photoCount, characteristicCount, titleLength),
                    buildSignals(signal, totalUnits, openCount, cartCount, orderCount, addToCartPercent, cartToOrderPercent,
                            titleLength, descriptionLength, photoCount, characteristicCount)
            ));
        }

        if (openCount >= HIGH_TRAFFIC_THRESHOLD
                && ((addToCartPercent > 0 && addToCartPercent < LOW_ADD_TO_CART_THRESHOLD)
                || (cartToOrderPercent > 0 && cartToOrderPercent < LOW_CART_TO_ORDER_THRESHOLD))) {
            int score = clamp(40 + openScore(openCount)
                    + (addToCartPercent > 0 && addToCartPercent < 5 ? 20 : 10)
                    + (cartToOrderPercent > 0 && cartToOrderPercent < 10 ? 20 : 10)
                    + stockBoost);
            opportunities.add(new ComputedOpportunity(
                    SeoOpportunityType.HIGH_TRAFFIC_LOW_CONVERSION,
                    score,
                    "Product draws traffic but converts weakly: opens=%d, addToCart=%d%%, cartToOrder=%d%%."
                            .formatted(openCount, addToCartPercent, cartToOrderPercent),
                    "Improve first image, title clarity, offer messaging, and above-the-fold content.",
                    buildSignals(signal, totalUnits, openCount, cartCount, orderCount, addToCartPercent, cartToOrderPercent,
                            titleLength, descriptionLength, photoCount, characteristicCount)
            ));
        }

        if (cardActive && totalUnits > 0 && openCount >= MODERATE_OPEN_THRESHOLD
                && (orderCount <= 1 || (cartToOrderPercent > 0 && cartToOrderPercent < 15))) {
            int score = clamp(35 + openScore(openCount)
                    + (totalUnits > 10 ? 10 : 5)
                    + (orderCount == 0 ? 20 : 10)
                    + (cartToOrderPercent > 0 && cartToOrderPercent < 10 ? 15 : 10));
            opportunities.add(new ComputedOpportunity(
                    SeoOpportunityType.IN_STOCK_WEAK_FUNNEL,
                    score,
                    "Active in-stock product is not converting enough relative to traffic: stock=%d, opens=%d, orders=%d."
                            .formatted(totalUnits, openCount, orderCount),
                    "Tighten listing clarity, benefits, and trust signals before driving more traffic.",
                    buildSignals(signal, totalUnits, openCount, cartCount, orderCount, addToCartPercent, cartToOrderPercent,
                            titleLength, descriptionLength, photoCount, characteristicCount)
            ));
        }

        if (!cardActive && (openCount >= 20 || orderCount > 0)) {
            int score = clamp(55 + openScore(openCount) + (orderCount > 0 ? 15 : 0));
            opportunities.add(new ComputedOpportunity(
                    SeoOpportunityType.INACTIVE_BUT_DEMANDED,
                    score,
                    "Inactive card still shows demand signals: opens=%d, orders=%d.".formatted(openCount, orderCount),
                    "Reactivate the listing or audit why it is inactive before demand is lost.",
                    buildSignals(signal, totalUnits, openCount, cartCount, orderCount, addToCartPercent, cartToOrderPercent,
                            titleLength, descriptionLength, photoCount, characteristicCount)
            ));
        }

        if (photoCount < 3 && (openCount >= MODERATE_OPEN_THRESHOLD || totalUnits > 0)) {
            int score = clamp(35 + demandBoost + (photoCount == 0 ? 20 : 10) + (cardActive ? 5 : 0));
            opportunities.add(new ComputedOpportunity(
                    SeoOpportunityType.LOW_MEDIA_RICHNESS,
                    score,
                    "Media coverage is weak for current demand: photos=%d, opens=%d, stock=%d."
                            .formatted(photoCount, openCount, totalUnits),
                    "Add richer photo coverage and stronger visual merchandising for the listing.",
                    buildSignals(signal, totalUnits, openCount, cartCount, orderCount, addToCartPercent, cartToOrderPercent,
                            titleLength, descriptionLength, photoCount, characteristicCount)
            ));
        }

        return opportunities;
    }

    private SeoOpportunityResponse toResponse(WbSeoOpportunityEntity entity) {
        return new SeoOpportunityResponse(
                entity.getId(),
                entity.getCard().getId(),
                entity.getNmId(),
                entity.getProductTitle(),
                Boolean.TRUE.equals(entity.getCardActive()),
                entity.getOpportunityType(),
                entity.getScore(),
                entity.getReasonSummary(),
                entity.getSuggestedOptimizationFocus(),
                entity.getSignals(),
                entity.getCreatedAt().toString(),
                entity.getUpdatedAt().toString()
        );
    }

    private Sort sortFor(SeoOpportunitySort sort) {
        return switch (sort) {
            case CREATED_AT_DESC -> Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("score"), Sort.Order.desc("id"));
            case UPDATED_AT_DESC -> Sort.by(Sort.Order.desc("updatedAt"), Sort.Order.desc("score"), Sort.Order.desc("id"));
            case SCORE_DESC -> Sort.by(Sort.Order.desc("score"), Sort.Order.desc("updatedAt"), Sort.Order.desc("id"));
        };
    }

    private String keyOf(WbSeoOpportunityEntity entity) {
        return keyOf(entity.getNmId(), entity.getOpportunityType());
    }

    private String keyOf(Long nmId, SeoOpportunityType opportunityType) {
        return nmId + "|" + opportunityType.name();
    }

    private int demandBoost(long openCount, long orderCount, int comparisonOpenDynamic) {
        int score = openScore(openCount);
        if (orderCount > 0) {
            score += 5;
        }
        if (comparisonOpenDynamic >= 20) {
            score += 10;
        } else if (comparisonOpenDynamic > 0) {
            score += 5;
        }
        return score;
    }

    private int openScore(long openCount) {
        if (openCount >= 200) {
            return 20;
        }
        if (openCount >= STRONG_OPEN_THRESHOLD) {
            return 15;
        }
        if (openCount >= MODERATE_OPEN_THRESHOLD) {
            return 10;
        }
        if (openCount > 0) {
            return 5;
        }
        return 0;
    }

    private String demandSuffix(long openCount, long orderCount) {
        if (openCount <= 0 && orderCount <= 0) {
            return ".";
        }
        return " while demand signals still exist (opens=%d, orders=%d).".formatted(openCount, orderCount);
    }

    private String resolveMetadataFocus(int descriptionLength, int photoCount, int characteristicCount, int titleLength) {
        List<String> focus = new ArrayList<>();
        if (titleLength == 0 || titleLength < MIN_STRONG_TITLE_LENGTH) {
            focus.add("rewrite the title");
        }
        if (descriptionLength < DEFAULT_MIN_DESCRIPTION_LENGTH) {
            focus.add("expand the description");
        }
        if (photoCount < 3) {
            focus.add("add richer photos");
        }
        if (characteristicCount < 3) {
            focus.add("fill key attributes");
        }
        if (focus.isEmpty()) {
            focus.add("review listing metadata");
        }
        return String.join(", ", focus) + ".";
    }

    private Map<String, Object> buildSignals(WbSeoOpportunityRepository.SeoSignalProjection signal,
                                             long totalUnits,
                                             long openCount,
                                             long cartCount,
                                             long orderCount,
                                             int addToCartPercent,
                                             int cartToOrderPercent,
                                             int titleLength,
                                             int descriptionLength,
                                             int photoCount,
                                             int characteristicCount) {
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("selectedWindowStart", signal.getSelectedStartDate() == null ? null : signal.getSelectedStartDate().toString());
        values.put("selectedWindowEnd", signal.getSelectedEndDate() == null ? null : signal.getSelectedEndDate().toString());
        values.put("currency", signal.getCurrency());
        values.put("openCount", openCount);
        values.put("cartCount", cartCount);
        values.put("orderCount", orderCount);
        values.put("totalUnits", totalUnits);
        values.put("addToCartPercent", addToCartPercent);
        values.put("cartToOrderPercent", cartToOrderPercent);
        values.put("titleLength", titleLength);
        values.put("descriptionLength", descriptionLength);
        values.put("photoCount", photoCount);
        values.put("characteristicCount", characteristicCount);
        values.put("cardActive", Boolean.TRUE.equals(signal.getCardActive()));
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

    private int jsonArraySize(String rawJson) {
        if (rawJson == null || rawJson.isBlank() || "null".equalsIgnoreCase(rawJson.trim())) {
            return 0;
        }
        try {
            List<Object> values = objectMapper.readValue(rawJson, new TypeReference<>() {
            });
            return values == null ? 0 : values.size();
        } catch (Exception ignored) {
            return 0;
        }
    }

    private record OptionalWindow(LocalDate selectedStartDate, LocalDate selectedEndDate) {
    }

    private record ComputedOpportunity(SeoOpportunityType type,
                                       int score,
                                       String reasonSummary,
                                       String suggestedOptimizationFocus,
                                       Map<String, Object> signals) {
    }
}
