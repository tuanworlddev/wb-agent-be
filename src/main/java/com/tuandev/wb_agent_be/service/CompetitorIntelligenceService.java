package com.tuandev.wb_agent_be.service;

import com.tuandev.wb_agent_be.config.CompetitorProperties;
import com.tuandev.wb_agent_be.domain.dto.competitor.CompetitorInsightListResponse;
import com.tuandev.wb_agent_be.domain.dto.competitor.CompetitorInsightResponse;
import com.tuandev.wb_agent_be.domain.dto.competitor.CompetitorInsightSort;
import com.tuandev.wb_agent_be.domain.dto.competitor.CompetitorTargetCreateRequest;
import com.tuandev.wb_agent_be.domain.dto.competitor.CompetitorTargetResponse;
import com.tuandev.wb_agent_be.domain.entity.CompetitorPricePosition;
import com.tuandev.wb_agent_be.domain.entity.CompetitorStrength;
import com.tuandev.wb_agent_be.domain.entity.CompetitorChangeDirection;
import com.tuandev.wb_agent_be.domain.entity.CompetitorChangeType;
import com.tuandev.wb_agent_be.domain.entity.ControlPlaneConfigKey;
import com.tuandev.wb_agent_be.domain.entity.ResearchSourceType;
import com.tuandev.wb_agent_be.domain.entity.WbCardEntity;
import com.tuandev.wb_agent_be.domain.entity.WbCompetitorChangeLogEntity;
import com.tuandev.wb_agent_be.domain.entity.WbCompetitorInsightEntity;
import com.tuandev.wb_agent_be.domain.entity.WbCompetitorSnapshotEntity;
import com.tuandev.wb_agent_be.domain.entity.WbCompetitorTargetEntity;
import com.tuandev.wb_agent_be.domain.entity.WbShopEntity;
import com.tuandev.wb_agent_be.domain.repository.WbAnalyticsProductSnapshotRepository;
import com.tuandev.wb_agent_be.domain.repository.WbCardRepository;
import com.tuandev.wb_agent_be.domain.repository.WbCompetitorChangeLogRepository;
import com.tuandev.wb_agent_be.domain.repository.WbCompetitorInsightRepository;
import com.tuandev.wb_agent_be.domain.repository.WbCompetitorSnapshotRepository;
import com.tuandev.wb_agent_be.domain.repository.WbCompetitorTargetRepository;
import com.tuandev.wb_agent_be.integration.wb.client.WbPublicCompetitorClient;
import com.tuandev.wb_agent_be.integration.wb.client.WbPublicCompetitorParser;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class CompetitorIntelligenceService {

    private static final BigDecimal PRICE_PARITY_DELTA = BigDecimal.valueOf(0.05);

    private final ShopService shopService;
    private final CompetitorProperties competitorProperties;
    private final WbCardRepository cardRepository;
    private final WbAnalyticsProductSnapshotRepository snapshotRepository;
    private final WbCompetitorTargetRepository competitorTargetRepository;
    private final WbCompetitorSnapshotRepository competitorSnapshotRepository;
    private final WbCompetitorChangeLogRepository competitorChangeLogRepository;
    private final WbCompetitorInsightRepository competitorInsightRepository;
    private final WbPublicCompetitorClient publicCompetitorClient;
    private final WbPublicCompetitorParser publicCompetitorParser;
    private final ControlPlaneService controlPlaneService;
    private final ResearchAugmentationService researchAugmentationService;

    @Transactional(readOnly = true)
    public List<CompetitorTargetResponse> listTargets(Long userId, Long shopId) {
        shopService.getOwnedShopOrThrow(userId, shopId);
        return competitorTargetRepository.findAllByShop_ShopIdOrderByUpdatedAtDesc(shopId).stream()
                .map(this::toTargetResponse)
                .toList();
    }

    @Transactional
    public UpsertTargetResult upsertTarget(Long userId, Long shopId, CompetitorTargetCreateRequest request) {
        WbShopEntity shop = shopService.getOwnedShopOrThrow(userId, shopId);
        WbCardEntity sellerCard = resolveSellerCard(shopId, request);
        Long competitorNmId = resolveCompetitorNmId(request);
        String competitorUrl = normalizeCompetitorUrl(competitorNmId, request.competitorUrl());
        String keywordLabel = normalizeNullable(request.keywordLabel());
        String categoryLabel = normalizeNullable(request.categoryLabel());
        OffsetDateTime now = OffsetDateTime.now();

        WbCompetitorTargetEntity entity = competitorTargetRepository
                .findByShop_ShopIdAndSellerCard_IdAndCompetitorNmId(shopId, sellerCard.getId(), competitorNmId)
                .orElseGet(() -> {
                    WbCompetitorTargetEntity target = new WbCompetitorTargetEntity();
                    target.setShop(shop);
                    target.setSellerCard(sellerCard);
                    target.setSellerNmId(sellerCard.getNmId());
                    target.setCompetitorNmId(competitorNmId);
                    target.setCreatedAt(now);
                    return target;
                });

        boolean created = entity.getId() == null;
        entity.setCompetitorUrl(competitorUrl);
        entity.setKeywordLabel(keywordLabel);
        entity.setCategoryLabel(categoryLabel);
        entity.setIsActive(true);
        entity.setUpdatedAt(now);
        entity = competitorTargetRepository.save(entity);
        return new UpsertTargetResult(toTargetResponse(entity), created);
    }

    @Transactional
    public void deleteTarget(Long userId, Long shopId, Long targetId) {
        shopService.getOwnedShopOrThrow(userId, shopId);
        WbCompetitorTargetEntity target = competitorTargetRepository.findByIdAndShop_ShopId(targetId, shopId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Competitor target not found"));
        competitorSnapshotRepository.deleteByCompetitorTarget_Id(targetId);
        competitorTargetRepository.delete(target);
        if (competitorTargetRepository.countByShop_ShopIdAndIsActiveTrue(shopId) == 0) {
            clearInsightsForShop(shopId);
            return;
        }
        rebuildInsightsFromPersistedSnapshots(target.getShop());
    }

    @Transactional
    public CompetitorInsightListResponse listInsights(Long userId,
                                                      Long shopId,
                                                      Integer minScore,
                                                      CompetitorPricePosition pricePosition,
                                                      CompetitorStrength contentStrength,
                                                      CompetitorInsightSort sort,
                                                      int page,
                                                      int size) {
        WbShopEntity shop = shopService.getOwnedShopOrThrow(userId, shopId);
        if (shouldRefresh(shopId)) {
            try {
                refreshCurrentState(shop);
            } catch (Exception ex) {
                log.warn("Competitor intelligence refresh failed for shop {}", shopId, ex);
            }
        }

        int normalizedPage = Math.max(page, 0);
        int normalizedSize = Math.min(Math.max(size, 1), 100);
        CompetitorInsightSort normalizedSort = sort == null ? CompetitorInsightSort.SCORE_DESC : sort;

        Page<WbCompetitorInsightEntity> result = competitorInsightRepository.findFilteredByShopId(
                shopId,
                minScore,
                pricePosition,
                contentStrength,
                PageRequest.of(normalizedPage, normalizedSize, sortFor(normalizedSort))
        );

        return new CompetitorInsightListResponse(
                result.getContent().stream().map(this::toInsightResponse).toList(),
                result.getNumber(),
                result.getSize(),
                result.getTotalElements(),
                result.getTotalPages(),
                normalizedSort
        );
    }

    public boolean isStale(Long shopId) {
        return shouldRefresh(shopId);
    }

    @Transactional
    public void refreshForShop(Long shopId) {
        WbShopEntity shop = shopService.getShopOrThrow(shopId);
        refreshCurrentState(shop);
    }

    public long countRecentMajorChanges(Long shopId, OffsetDateTime since) {
        return competitorChangeLogRepository.countByShop_ShopIdAndObservedAtAfter(shopId, since);
    }

    public List<String> listRecentMajorChangeSummaries(Long shopId, OffsetDateTime since) {
        return competitorChangeLogRepository.findTop10ByShop_ShopIdAndObservedAtAfterOrderByObservedAtDesc(shopId, since)
                .stream()
                .map(WbCompetitorChangeLogEntity::getSummary)
                .distinct()
                .toList();
    }

    @Transactional
    void refreshCurrentState(WbShopEntity shop) {
        if (!controlPlaneService.isFeatureEnabled(ControlPlaneConfigKey.FEATURE_COMPETITOR_RESEARCH)
                || !controlPlaneService.isResearchSourceAllowed(ResearchSourceType.WB_PUBLIC_PRODUCT_PAGE)) {
            log.info("Competitor refresh skipped for shop {} because the control-plane research policy disables WB public product observation", shop.getShopId());
            rebuildInsightsFromPersistedSnapshots(shop);
            return;
        }

        List<WbCompetitorTargetEntity> activeTargets = competitorTargetRepository.findAllByShop_ShopIdAndIsActiveTrueOrderByUpdatedAtDesc(shop.getShopId());
        if (activeTargets.isEmpty()) {
            clearInsightsForShop(shop.getShopId());
            return;
        }

        int processed = 0;
        for (WbCompetitorTargetEntity target : activeTargets) {
            if (processed >= competitorProperties.getMaxTargetsPerRefresh()) {
                log.info("Competitor target refresh limit reached for shop {}", shop.getShopId());
                break;
            }
            maybeDelay(processed);
            processed++;
            try {
                WbPublicCompetitorClient.ObservedCompetitorSnapshot observed = publicCompetitorClient.observeProduct(
                        target.getCompetitorNmId(),
                        queryHint(target)
                );
                upsertSnapshot(target, observed);
            } catch (Exception ex) {
                log.warn("Competitor target observation failed for shop {} sellerNmId {} competitorNmId {}",
                        shop.getShopId(), target.getSellerNmId(), target.getCompetitorNmId(), ex);
            }
        }

        rebuildInsightsFromPersistedSnapshots(shop);
    }

    @Transactional
    void rebuildInsightsFromPersistedSnapshots(WbShopEntity shop) {
        Long shopId = shop.getShopId();
        AnalyticsWindow window = resolveWindow(shopId);
        List<WbCompetitorInsightRepository.CompetitorSignalProjection> signals =
                competitorInsightRepository.findCompetitorSignalsByShopId(shopId, window.selectedStartDate(), window.selectedEndDate());

        Map<Long, WbCompetitorInsightEntity> existingByNmId = competitorInsightRepository.findAllByShop_ShopId(shopId).stream()
                .collect(Collectors.toMap(WbCompetitorInsightEntity::getNmId, insight -> insight, (left, right) -> left, LinkedHashMap::new));

        OffsetDateTime now = OffsetDateTime.now();
        List<WbCompetitorInsightEntity> toSave = new ArrayList<>();
        Set<Long> seenNmIds = new java.util.HashSet<>();

        for (WbCompetitorInsightRepository.CompetitorSignalProjection signal : signals) {
            ComputedCompetitorInsight computed = compute(signal);
            seenNmIds.add(signal.getNmId());

            WbCompetitorInsightEntity entity = existingByNmId.getOrDefault(signal.getNmId(), new WbCompetitorInsightEntity());
            boolean isNew = entity.getId() == null;
            if (isNew) {
                entity.setShop(shop);
                entity.setCard(cardRepository.getReferenceById(signal.getCardId()));
                entity.setNmId(signal.getNmId());
                entity.setCreatedAt(now);
            }

            entity.setProductTitle(signal.getProductTitle());
            entity.setScore(computed.score());
            entity.setPricePosition(computed.pricePosition());
            entity.setContentStrength(computed.contentStrength());
            entity.setImageStrength(computed.imageStrength());
            entity.setReviewStrength(computed.reviewStrength());
            entity.setGapSummary(computed.gapSummary());
            entity.setSuggestedImprovements(computed.suggestedImprovements());
            entity.setSupportingSignals(computed.supportingSignals());
            entity.setUpdatedAt(now);
            toSave.add(entity);
        }

        List<WbCompetitorInsightEntity> stale = existingByNmId.entrySet().stream()
                .filter(entry -> !seenNmIds.contains(entry.getKey()))
                .map(Map.Entry::getValue)
                .toList();

        competitorInsightRepository.saveAll(toSave);
        if (!stale.isEmpty()) {
            competitorInsightRepository.deleteAll(stale);
        }
    }

    private void clearInsightsForShop(Long shopId) {
        List<WbCompetitorInsightEntity> existing = competitorInsightRepository.findAllByShop_ShopId(shopId);
        if (!existing.isEmpty()) {
            competitorInsightRepository.deleteAll(existing);
        }
    }

    private boolean shouldRefresh(Long shopId) {
        long activeTargets = competitorTargetRepository.countByShop_ShopIdAndIsActiveTrue(shopId);
        if (activeTargets == 0) {
            return false;
        }
        long persistedSnapshots = competitorSnapshotRepository.countByShop_ShopId(shopId);
        if (persistedSnapshots < activeTargets) {
            return true;
        }
        OffsetDateTime cutoff = OffsetDateTime.now().minus(competitorProperties.getStaleAfter());
        return competitorSnapshotRepository.countByShop_ShopIdAndObservedAtBefore(shopId, cutoff) > 0;
    }

    private void upsertSnapshot(WbCompetitorTargetEntity target, WbPublicCompetitorClient.ObservedCompetitorSnapshot observed) {
        OffsetDateTime now = OffsetDateTime.now();
        WbCompetitorSnapshotEntity existing = competitorSnapshotRepository.findByCompetitorTarget_Id(target.getId()).orElse(null);
        if (existing != null) {
            persistChangeLogs(target, existing, observed, now);
        }

        WbCompetitorSnapshotEntity entity = existing != null ? existing : competitorSnapshotRepository.findByCompetitorTarget_Id(target.getId())
                .orElseGet(() -> {
                    WbCompetitorSnapshotEntity snapshot = new WbCompetitorSnapshotEntity();
                    snapshot.setShop(target.getShop());
                    snapshot.setSellerCard(target.getSellerCard());
                    snapshot.setSellerNmId(target.getSellerNmId());
                    snapshot.setCompetitorTarget(target);
                    snapshot.setCompetitorNmId(target.getCompetitorNmId());
                    snapshot.setCreatedAt(now);
                    return snapshot;
                });

        entity.setTitle(observed.title());
        entity.setPrice(observed.price());
        entity.setRating(observed.rating());
        entity.setReviewCount(observed.reviewCount());
        entity.setImageCount(observed.imageCount());
        entity.setAttributeRichness(observed.attributeRichness());
        entity.setKeywordLabel(target.getKeywordLabel());
        entity.setCategoryLabel(target.getCategoryLabel());
        entity.setRawPayload(observed.rawPayload());
        entity.setObservedAt(now);
        entity.setUpdatedAt(now);
        competitorSnapshotRepository.save(entity);
    }

    private void persistChangeLogs(WbCompetitorTargetEntity target,
                                   WbCompetitorSnapshotEntity previous,
                                   WbPublicCompetitorClient.ObservedCompetitorSnapshot observed,
                                   OffsetDateTime observedAt) {
        List<WbCompetitorChangeLogEntity> changes = new ArrayList<>();
        maybeAddPriceChange(changes, target, previous, observed, observedAt);
        maybeAddCountChange(changes, target, previous, observed, observedAt, CompetitorChangeType.CONTENT,
                previous.getAttributeRichness(), observed.attributeRichness(), 1,
                "Competitor content richness improved", "Competitor content richness dropped");
        maybeAddCountChange(changes, target, previous, observed, observedAt, CompetitorChangeType.IMAGES,
                previous.getImageCount(), observed.imageCount(), 1,
                "Competitor image coverage improved", "Competitor image coverage dropped");
        maybeAddRatingChange(changes, target, previous, observed, observedAt);
        maybeAddCountChange(changes, target, previous, observed, observedAt, CompetitorChangeType.REVIEWS,
                previous.getReviewCount(), observed.reviewCount(), 5,
                "Competitor review proof improved", "Competitor review proof dropped");
        if (!changes.isEmpty()) {
            competitorChangeLogRepository.saveAll(changes);
        }
    }

    private void maybeAddPriceChange(List<WbCompetitorChangeLogEntity> changes,
                                     WbCompetitorTargetEntity target,
                                     WbCompetitorSnapshotEntity previous,
                                     WbPublicCompetitorClient.ObservedCompetitorSnapshot observed,
                                     OffsetDateTime observedAt) {
        if (previous.getPrice() == null || observed.price() == null || previous.getPrice().compareTo(BigDecimal.ZERO) <= 0) {
            return;
        }
        BigDecimal baseline = previous.getPrice();
        BigDecimal delta = observed.price().subtract(baseline).abs();
        BigDecimal percent = delta.divide(baseline, 4, RoundingMode.HALF_UP);
        if (percent.compareTo(BigDecimal.valueOf(0.05)) < 0) {
            return;
        }

        CompetitorChangeDirection direction = observed.price().compareTo(previous.getPrice()) < 0
                ? CompetitorChangeDirection.IMPROVED
                : CompetitorChangeDirection.DROPPED;
        String summary = direction == CompetitorChangeDirection.IMPROVED
                ? "Competitor price became more aggressive"
                : "Competitor price moved upward";
        changes.add(buildChange(target, previous, observedAt, CompetitorChangeType.PRICE, direction,
                Map.of("price", previous.getPrice()),
                Map.of("price", observed.price()),
                summary));
    }

    private void maybeAddRatingChange(List<WbCompetitorChangeLogEntity> changes,
                                      WbCompetitorTargetEntity target,
                                      WbCompetitorSnapshotEntity previous,
                                      WbPublicCompetitorClient.ObservedCompetitorSnapshot observed,
                                      OffsetDateTime observedAt) {
        if (previous.getRating() == null || observed.rating() == null) {
            return;
        }
        BigDecimal delta = observed.rating().subtract(previous.getRating()).abs();
        if (delta.compareTo(BigDecimal.valueOf(0.1)) < 0) {
            return;
        }
        CompetitorChangeDirection direction = observed.rating().compareTo(previous.getRating()) > 0
                ? CompetitorChangeDirection.IMPROVED
                : CompetitorChangeDirection.DROPPED;
        String summary = direction == CompetitorChangeDirection.IMPROVED
                ? "Competitor rating improved"
                : "Competitor rating dropped";
        changes.add(buildChange(target, previous, observedAt, CompetitorChangeType.RATING, direction,
                Map.of("rating", previous.getRating()),
                Map.of("rating", observed.rating()),
                summary));
    }

    private void maybeAddCountChange(List<WbCompetitorChangeLogEntity> changes,
                                     WbCompetitorTargetEntity target,
                                     WbCompetitorSnapshotEntity previous,
                                     WbPublicCompetitorClient.ObservedCompetitorSnapshot observed,
                                     OffsetDateTime observedAt,
                                     CompetitorChangeType changeType,
                                     Integer before,
                                     Integer after,
                                     int threshold,
                                     String improvedSummary,
                                     String droppedSummary) {
        if (before == null || after == null || Math.abs(after - before) < threshold || before.equals(after)) {
            return;
        }
        CompetitorChangeDirection direction = after > before
                ? CompetitorChangeDirection.IMPROVED
                : CompetitorChangeDirection.DROPPED;
        String summary = direction == CompetitorChangeDirection.IMPROVED ? improvedSummary : droppedSummary;
        changes.add(buildChange(target, previous, observedAt, changeType, direction,
                Map.of("value", before),
                Map.of("value", after),
                summary));
    }

    private WbCompetitorChangeLogEntity buildChange(WbCompetitorTargetEntity target,
                                                    WbCompetitorSnapshotEntity previous,
                                                    OffsetDateTime observedAt,
                                                    CompetitorChangeType changeType,
                                                    CompetitorChangeDirection direction,
                                                    Map<String, Object> beforeValue,
                                                    Map<String, Object> afterValue,
                                                    String summary) {
        WbCompetitorChangeLogEntity entity = new WbCompetitorChangeLogEntity();
        entity.setShop(target.getShop());
        entity.setCompetitorTarget(target);
        entity.setSellerNmId(previous.getSellerNmId());
        entity.setCompetitorNmId(previous.getCompetitorNmId());
        entity.setChangeType(changeType);
        entity.setChangeDirection(direction);
        entity.setBeforeValue(new HashMap<>(beforeValue));
        entity.setAfterValue(new HashMap<>(afterValue));
        entity.setSummary(summary);
        entity.setObservedAt(observedAt);
        entity.setCreatedAt(observedAt);
        return entity;
    }

    private ComputedCompetitorInsight compute(WbCompetitorInsightRepository.CompetitorSignalProjection signal) {
        int sellerContentScore = clamp(rawInt(signal.getSellerTitleLength()) / 2
                + Math.min(35, rawInt(signal.getSellerDescriptionLength()) / 12)
                + Math.min(30, rawInt(signal.getSellerCharacteristicCount()) * 6));
        int competitorContentScore = clamp(18
                + Math.min(25, rawInt(signal.getCompetitorAvgAttributeRichness()) * 8)
                + Math.min(15, rawInt(signal.getCompetitorCount()) * 3));

        CompetitorPricePosition pricePosition = comparePrice(signal.getSellerObservedPrice(), signal.getCompetitorMedianPrice());
        CompetitorStrength contentStrength = compareScoreStrength(sellerContentScore, competitorContentScore);
        CompetitorStrength imageStrength = compareCountStrength(rawInt(signal.getSellerPhotoCount()), rawInt(signal.getCompetitorAvgImageCount()));
        CompetitorStrength reviewStrength = compareReviewStrength(signal.getSellerProductRating(), signal.getCompetitorAvgRating(), rawInt(signal.getCompetitorAvgReviewCount()));

        int score = 0;
        score += weight(pricePosition == CompetitorPricePosition.PREMIUM, 25);
        score += weight(contentStrength == CompetitorStrength.WEAKER, 30);
        score += weight(imageStrength == CompetitorStrength.WEAKER, 20);
        score += weight(reviewStrength == CompetitorStrength.WEAKER, 15);
        score += Math.min(10, (int) Math.round(rawLong(signal.getSelectedOpenCount()) / 20.0));
        if (rawLong(signal.getTotalUnits()) > 0) {
            score += 5;
        }
        score += Math.min(5, rawInt(signal.getSeoMaxScore()) / 20);
        score += Math.min(5, rawInt(signal.getAdsScore()) / 20);
        score = clamp(score);

        List<String> gaps = new ArrayList<>();
        List<String> actions = new ArrayList<>();
        if (pricePosition == CompetitorPricePosition.PREMIUM) {
            gaps.add("seller price sits above the competitor cohort");
            actions.add("justify the premium with stronger proof points or revisit pricing");
        }
        if (contentStrength == CompetitorStrength.WEAKER) {
            gaps.add("listing richness is thinner than the competitor cohort");
            actions.add("expand title clarity, description depth, and characteristics");
        }
        if (imageStrength == CompetitorStrength.WEAKER) {
            gaps.add("image coverage trails the competitor cohort");
            actions.add("add more persuasive media and stronger first-image coverage");
        }
        if (reviewStrength == CompetitorStrength.WEAKER) {
            gaps.add("review proof is weaker than the competitor cohort");
            actions.add("improve post-purchase review capture and trust signals");
        }
        if (gaps.isEmpty()) {
            gaps.add("competitor targets do not currently show a clear structural advantage");
            actions.add("keep monitoring price, content, and review movement");
        }

        Map<String, Object> supportingSignals = new LinkedHashMap<>();
        supportingSignals.put("competitorCount", rawInt(signal.getCompetitorCount()));
        supportingSignals.put("sellerObservedPrice", decimalOrNull(signal.getSellerObservedPrice()));
        supportingSignals.put("competitorMedianPrice", decimalOrNull(signal.getCompetitorMedianPrice()));
        supportingSignals.put("sellerProductRating", decimalOrNull(signal.getSellerProductRating()));
        supportingSignals.put("competitorAvgRating", decimalOrNull(signal.getCompetitorAvgRating()));
        supportingSignals.put("competitorAvgReviewCount", rawInt(signal.getCompetitorAvgReviewCount()));
        supportingSignals.put("sellerPhotoCount", rawInt(signal.getSellerPhotoCount()));
        supportingSignals.put("competitorAvgImageCount", rawInt(signal.getCompetitorAvgImageCount()));
        supportingSignals.put("sellerCharacteristicCount", rawInt(signal.getSellerCharacteristicCount()));
        supportingSignals.put("competitorAvgAttributeRichness", rawInt(signal.getCompetitorAvgAttributeRichness()));
        supportingSignals.put("selectedOpenCount", rawLong(signal.getSelectedOpenCount()));
        supportingSignals.put("totalUnits", rawLong(signal.getTotalUnits()));
        supportingSignals.put("seoMaxScore", rawInt(signal.getSeoMaxScore()));
        supportingSignals.put("adsScore", rawInt(signal.getAdsScore()));
        supportingSignals.put("latestObservedAt", signal.getLatestObservedAt() != null ? signal.getLatestObservedAt().toString() : null);

        ResearchAugmentationService.ResearchAugmentationBundle bundle = researchAugmentationService.retrieveForPath(
                ResearchAugmentationService.ResearchRuntimePath.COMPETITOR_REASONING,
                buildCompetitorResearchQuery(signal, pricePosition, contentStrength, imageStrength, reviewStrength)
        );
        if (bundle.hasResearch()) {
            supportingSignals.put("shopSignalSummary", "seller price/content/review gaps derived from persisted card, stock, analytics, SEO, and ads signals");
            supportingSignals.putAll(bundle.toMetadata());
        }

        return new ComputedCompetitorInsight(
                score,
                pricePosition,
                contentStrength,
                imageStrength,
                reviewStrength,
                String.join(", ", gaps) + "." + (bundle.hasResearch() ? " " + bundle.researchInfluenceSummary() : ""),
                String.join("; ", actions) + "." + (bundle.hasResearch() ? " Approved guidance reinforced the same improvement direction." : ""),
                supportingSignals
        );
    }

    private String buildCompetitorResearchQuery(WbCompetitorInsightRepository.CompetitorSignalProjection signal,
                                                CompetitorPricePosition pricePosition,
                                                CompetitorStrength contentStrength,
                                                CompetitorStrength imageStrength,
                                                CompetitorStrength reviewStrength) {
        List<String> terms = new ArrayList<>();
        terms.add(Objects.toString(signal.getProductTitle(), ""));
        if (pricePosition == CompetitorPricePosition.PREMIUM) {
            terms.add("premium pricing proof");
        }
        if (contentStrength == CompetitorStrength.WEAKER) {
            terms.add("listing content richness attributes");
        }
        if (imageStrength == CompetitorStrength.WEAKER) {
            terms.add("image coverage product media");
        }
        if (reviewStrength == CompetitorStrength.WEAKER) {
            terms.add("review proof trust signals");
        }
        if (terms.size() == 1) {
            terms.add("competitor listing quality");
        }
        return terms.stream().filter(term -> term != null && !term.isBlank()).collect(Collectors.joining(" "));
    }

    private Sort sortFor(CompetitorInsightSort sort) {
        return switch (sort) {
            case UPDATED_AT_DESC -> Sort.by(Sort.Order.desc("updatedAt"), Sort.Order.desc("score"));
            case SCORE_DESC -> Sort.by(Sort.Order.desc("score"), Sort.Order.desc("updatedAt"));
        };
    }

    private AnalyticsWindow resolveWindow(Long shopId) {
        return snapshotRepository.findTopByShop_ShopIdOrderBySelectedEndDateDescIdDesc(shopId)
                .map(snapshot -> new AnalyticsWindow(snapshot.getSelectedStartDate(), snapshot.getSelectedEndDate()))
                .orElseGet(() -> new AnalyticsWindow(null, null));
    }

    private WbCardEntity resolveSellerCard(Long shopId, CompetitorTargetCreateRequest request) {
        WbCardEntity byCardId = null;
        if (request.sellerCardId() != null) {
            byCardId = cardRepository.findByIdAndShop_ShopId(request.sellerCardId(), shopId)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Seller card not found"));
        }
        if (request.sellerNmId() != null) {
            WbCardEntity byNmId = cardRepository.findByShop_ShopIdAndNmId(shopId, request.sellerNmId())
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Seller card not found"));
            if (byCardId != null && !Objects.equals(byCardId.getId(), byNmId.getId())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Seller card reference is inconsistent");
            }
            return byNmId;
        }
        if (byCardId != null) {
            return byCardId;
        }
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Seller card reference is required");
    }

    private Long resolveCompetitorNmId(CompetitorTargetCreateRequest request) {
        if (request.competitorNmId() != null) {
            return request.competitorNmId();
        }
        Long parsed = publicCompetitorParser.extractNmIdFromUrl(request.competitorUrl());
        if (parsed != null) {
            return parsed;
        }
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Competitor nmId or URL is required");
    }

    private String normalizeCompetitorUrl(Long competitorNmId, String competitorUrl) {
        if (competitorUrl != null && !competitorUrl.isBlank()) {
            return competitorUrl.trim();
        }
        return "https://www.wildberries.ru/catalog/" + competitorNmId + "/detail.aspx";
    }

    private String normalizeNullable(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private String queryHint(WbCompetitorTargetEntity target) {
        if (target.getKeywordLabel() != null && !target.getKeywordLabel().isBlank()) {
            return target.getKeywordLabel();
        }
        if (target.getSellerCard().getTitle() != null && !target.getSellerCard().getTitle().isBlank()) {
            return target.getSellerCard().getTitle();
        }
        if (target.getCategoryLabel() != null && !target.getCategoryLabel().isBlank()) {
            return target.getCategoryLabel();
        }
        return target.getCompetitorNmId().toString();
    }

    private void maybeDelay(int processedCount) {
        if (processedCount <= 0 || competitorProperties.getRequestDelay().isZero() || competitorProperties.getRequestDelay().isNegative()) {
            return;
        }
        try {
            Thread.sleep(competitorProperties.getRequestDelay().toMillis());
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
    }

    private CompetitorPricePosition comparePrice(Double sellerObservedPrice, Double competitorMedianPrice) {
        if (sellerObservedPrice == null || competitorMedianPrice == null || competitorMedianPrice <= 0) {
            return CompetitorPricePosition.UNKNOWN;
        }
        BigDecimal seller = BigDecimal.valueOf(sellerObservedPrice);
        BigDecimal competitor = BigDecimal.valueOf(competitorMedianPrice);
        if (seller.compareTo(competitor.multiply(BigDecimal.ONE.subtract(PRICE_PARITY_DELTA))) < 0) {
            return CompetitorPricePosition.CHEAPER;
        }
        if (seller.compareTo(competitor.multiply(BigDecimal.ONE.add(PRICE_PARITY_DELTA))) > 0) {
            return CompetitorPricePosition.PREMIUM;
        }
        return CompetitorPricePosition.PARITY;
    }

    private CompetitorStrength compareScoreStrength(int sellerScore, int competitorScore) {
        if (competitorScore <= 0) {
            return CompetitorStrength.UNKNOWN;
        }
        if (sellerScore + 8 < competitorScore) {
            return CompetitorStrength.WEAKER;
        }
        if (sellerScore > competitorScore + 8) {
            return CompetitorStrength.STRONGER;
        }
        return CompetitorStrength.PARITY;
    }

    private CompetitorStrength compareCountStrength(int sellerCount, int competitorCount) {
        if (competitorCount <= 0) {
            return CompetitorStrength.UNKNOWN;
        }
        if (sellerCount + 1 < competitorCount) {
            return CompetitorStrength.WEAKER;
        }
        if (sellerCount > competitorCount + 1) {
            return CompetitorStrength.STRONGER;
        }
        return CompetitorStrength.PARITY;
    }

    private CompetitorStrength compareReviewStrength(Double sellerRating, Double competitorRating, int competitorReviewCount) {
        if (sellerRating == null || competitorRating == null || competitorReviewCount <= 0) {
            return CompetitorStrength.UNKNOWN;
        }
        if (sellerRating + 0.15 < competitorRating && competitorReviewCount >= 10) {
            return CompetitorStrength.WEAKER;
        }
        if (sellerRating > competitorRating + 0.15 && competitorReviewCount >= 10) {
            return CompetitorStrength.STRONGER;
        }
        return CompetitorStrength.PARITY;
    }

    private int weight(boolean applies, int points) {
        return applies ? points : 0;
    }

    private int clamp(int value) {
        return Math.max(0, Math.min(100, value));
    }

    private int rawInt(Number value) {
        return value == null ? 0 : (int) Math.round(value.doubleValue());
    }

    private long rawLong(Number value) {
        return value == null ? 0L : Math.round(value.doubleValue());
    }

    private Double decimalOrNull(Double value) {
        if (value == null) {
            return null;
        }
        return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP).doubleValue();
    }

    private CompetitorTargetResponse toTargetResponse(WbCompetitorTargetEntity entity) {
        return new CompetitorTargetResponse(
                entity.getId(),
                entity.getSellerCard().getId(),
                entity.getSellerNmId(),
                entity.getCompetitorNmId(),
                entity.getCompetitorUrl(),
                entity.getKeywordLabel(),
                entity.getCategoryLabel(),
                Boolean.TRUE.equals(entity.getIsActive()),
                entity.getCreatedAt().toString(),
                entity.getUpdatedAt().toString()
        );
    }

    private CompetitorInsightResponse toInsightResponse(WbCompetitorInsightEntity entity) {
        return new CompetitorInsightResponse(
                entity.getId(),
                entity.getCard().getId(),
                entity.getNmId(),
                entity.getProductTitle(),
                entity.getScore(),
                entity.getPricePosition(),
                entity.getContentStrength(),
                entity.getImageStrength(),
                entity.getReviewStrength(),
                entity.getGapSummary(),
                entity.getSuggestedImprovements(),
                entity.getSupportingSignals(),
                entity.getCreatedAt().toString(),
                entity.getUpdatedAt().toString()
        );
    }

    public record UpsertTargetResult(CompetitorTargetResponse response, boolean created) {
    }

    private record ComputedCompetitorInsight(
            int score,
            CompetitorPricePosition pricePosition,
            CompetitorStrength contentStrength,
            CompetitorStrength imageStrength,
            CompetitorStrength reviewStrength,
            String gapSummary,
            String suggestedImprovements,
            Map<String, Object> supportingSignals
    ) {
    }

    private record AnalyticsWindow(LocalDate selectedStartDate, LocalDate selectedEndDate) {
    }
}
