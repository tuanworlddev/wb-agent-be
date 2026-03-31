package com.tuandev.wb_agent_be.service;

import com.tuandev.wb_agent_be.domain.dto.recommendation.RecommendationListResponse;
import com.tuandev.wb_agent_be.domain.dto.recommendation.RecommendationResponse;
import com.tuandev.wb_agent_be.domain.dto.recommendation.RecommendationSort;
import com.tuandev.wb_agent_be.domain.entity.AiAnalysisIntent;
import com.tuandev.wb_agent_be.domain.entity.AiRiskLevel;
import com.tuandev.wb_agent_be.domain.entity.RecommendationPriority;
import com.tuandev.wb_agent_be.domain.entity.RecommendationSourceType;
import com.tuandev.wb_agent_be.domain.entity.RecommendationStatus;
import com.tuandev.wb_agent_be.domain.entity.SkuProblemType;
import com.tuandev.wb_agent_be.domain.entity.StrategyStatus;
import com.tuandev.wb_agent_be.domain.entity.StrategyType;
import com.tuandev.wb_agent_be.domain.entity.WbAiAnalysisRequestEntity;
import com.tuandev.wb_agent_be.domain.entity.WbAiRecommendationEntity;
import com.tuandev.wb_agent_be.domain.entity.WbCardEntity;
import com.tuandev.wb_agent_be.domain.entity.WbRecommendationEntity;
import com.tuandev.wb_agent_be.domain.entity.WbShopEntity;
import com.tuandev.wb_agent_be.domain.entity.WbSkuProblemEntity;
import com.tuandev.wb_agent_be.domain.repository.WbCardRepository;
import com.tuandev.wb_agent_be.domain.repository.WbStrategyRepository;
import com.tuandev.wb_agent_be.domain.repository.WbRecommendationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class RecommendationService {

    private final ShopService shopService;
    private final WbRecommendationRepository recommendationRepository;
    private final WbStrategyRepository strategyRepository;
    private final WbCardRepository cardRepository;
    private final DecisionLearningService decisionLearningService;
    private final DecisionMarketIntelligenceService decisionMarketIntelligenceService;
    private final ResearchAugmentationService researchAugmentationService;
    private final MerchandisingDecisionService merchandisingDecisionService;

    @Transactional
    public List<WbRecommendationEntity> createRecommendations(WbShopEntity shop,
                                                              WbAiAnalysisRequestEntity analysisRequest,
                                                              WbAiRecommendationEntity aiRecommendation) {
        int recommendationCount = determineRecommendationCount(aiRecommendation);
        OffsetDateTime createdAt = aiRecommendation.getGeneratedAt() == null ? OffsetDateTime.now() : aiRecommendation.getGeneratedAt();
        DecisionLearningService.DecisionLearningProfile learningProfile =
                decisionLearningService.recommendationProfile(shop.getShopId(), analysisRequest.getIntent());
        DecisionMarketIntelligenceService.DecisionMarketProfile marketProfile =
                decisionMarketIntelligenceService.recommendationProfile(shop.getShopId(), analysisRequest.getIntent());
        List<com.tuandev.wb_agent_be.domain.entity.WbStrategyEntity> activeStrategies =
                strategyRepository.findAllByShop_ShopIdAndStatusOrderByPriorityScoreDescCreatedAtDesc(
                        shop.getShopId(),
                        StrategyStatus.ACTIVE
                );
        StrategyType dominantStrategyType = activeStrategies.isEmpty() ? null : activeStrategies.getFirst().getStrategyType();

        List<WbRecommendationEntity> recommendations = new ArrayList<>();
        for (int index = 0; index < recommendationCount; index++) {
            String keyFinding = pick(aiRecommendation.getKeyFindings(), index, "Review product performance signal.");
            String reason = pick(aiRecommendation.getReasons(), index, aiRecommendation.getSummary());
            String suggestedAction = pick(aiRecommendation.getSuggestedActions(), index, "Review this recommendation manually.");
            String dedupeKey = buildDedupeKey(analysisRequest.getIntent(), keyFinding, suggestedAction);
            OffsetDateTime timestamp = createdAt.plusNanos(index);

            WbRecommendationEntity recommendation = recommendationRepository
                    .findFirstByShop_ShopIdAndDedupeKeyAndStatusInOrderByCreatedAtAsc(
                            shop.getShopId(),
                            dedupeKey,
                            List.of(RecommendationStatus.OPEN, RecommendationStatus.ACKNOWLEDGED)
                    )
                    .orElseGet(WbRecommendationEntity::new);

            boolean isNew = recommendation.getId() == null;
            if (isNew) {
                recommendation.setShop(shop);
                recommendation.setStatus(RecommendationStatus.OPEN);
                recommendation.setCreatedAt(timestamp);
                recommendation.setResolvedAt(null);
            }

            recommendation.setSourceType(RecommendationSourceType.AI_ANALYSIS);
            recommendation.setSkuProblem(null);
            recommendation.setProblemType(null);
            recommendation.setNmId(null);
            recommendation.setCardId(null);
            recommendation.setAnalysisRequest(analysisRequest);
            recommendation.setAiRecommendation(aiRecommendation);
            recommendation.setIntent(analysisRequest.getIntent());
            RecommendationPriority basePriority = resolvePriority(
                    analysisRequest.getIntent(),
                    aiRecommendation.getRiskLevel(),
                    keyFinding,
                    reason,
                    suggestedAction
            );
            ResearchAugmentationService.ResearchAugmentationBundle researchBundle =
                    researchAugmentationService.retrieveForPath(
                            ResearchAugmentationService.ResearchRuntimePath.RECOMMENDATION_GENERATION,
                            buildRecommendationResearchQuery(analysisRequest.getIntent(), keyFinding, suggestedAction)
                    );
            MerchandisingDecisionService.MerchandisingDecisionProfile merchandisingProfile =
                    merchandisingDecisionService.recommendationProfile(
                            analysisRequest.getIntent(),
                            basePriority,
                            activeStrategies.size(),
                            dominantStrategyType,
                            learningProfile,
                            marketProfile,
                            researchBundle
                    );
            RecommendationPriority learningAdjustedPriority = adjustPriority(basePriority, learningProfile.priorityAdjustment());
            RecommendationPriority marketAdjustedPriority = adjustPriority(learningAdjustedPriority, marketProfile.priorityAdjustment());
            recommendation.setPriority(adjustPriority(marketAdjustedPriority, merchandisingProfile.priorityAdjustment()));
            recommendation.setRiskLevel(aiRecommendation.getRiskLevel());
            recommendation.setTitle(buildTitle(analysisRequest.getIntent(), keyFinding, suggestedAction));
            recommendation.setSummary(appendMerchandisingSummary(aiRecommendation.getSummary(), merchandisingProfile));
            recommendation.setReason(appendDecisionReason(reason, learningProfile, marketProfile, merchandisingProfile, researchBundle));
            recommendation.setSuggestedAction(suggestedAction);
            recommendation.setDedupeKey(dedupeKey);
            recommendation.setLearningInfluenceSummary(learningProfile.influenceSummary());
            recommendation.setLearningSignalCount(learningProfile.signalCount());
            recommendation.setLearningConfidenceAdjustment(learningProfile.confidenceAdjustment());
            recommendation.setCompetitorInfluenceSummary(marketProfile.competitorInfluenceSummary());
            recommendation.setCompetitorSignalStrength(marketProfile.competitorSignalStrength());
            recommendation.setMarketTrendSummary(marketProfile.marketTrendSummary());
            recommendation.setMarketTrendSignalStrength(marketProfile.marketTrendSignalStrength());
            recommendation.setMerchandisingDetails(merchandisingDetails(merchandisingProfile, researchBundle, dominantStrategyType));
            recommendation.setUpdatedAt(timestamp);
            if (recommendation.getStatus() == RecommendationStatus.OPEN || recommendation.getStatus() == RecommendationStatus.ACKNOWLEDGED) {
                recommendation.setResolvedAt(null);
            }
            recommendations.add(recommendation);
        }

        return recommendationRepository.saveAll(recommendations);
    }

    public RecommendationListResponse listRecommendations(Long userId,
                                                          Long shopId,
                                                          RecommendationStatus status,
                                                          RecommendationPriority priority,
                                                          AiAnalysisIntent intent,
                                                          SkuProblemType problemType,
                                                          Long nmId,
                                                          RecommendationSourceType sourceType,
                                                          LocalDate createdFrom,
                                                          LocalDate createdTo,
                                                          RecommendationSort sort,
                                                          int page,
                                                          int size) {
        shopService.getOwnedShopOrThrow(userId, shopId);

        int normalizedPage = Math.max(page, 0);
        int normalizedSize = Math.min(Math.max(size, 1), 100);
        RecommendationSort normalizedSort = sort == null ? RecommendationSort.PRIORITY_DESC : sort;

        OffsetDateTime createdFromTs = toCreatedFrom(createdFrom);
        OffsetDateTime createdToTs = toCreatedTo(createdTo);

        List<RecommendationResponse> filtered = recommendationRepository.findByShop_ShopId(shopId).stream()
                .filter(recommendation -> status == null || recommendation.getStatus() == status)
                .filter(recommendation -> priority == null || recommendation.getPriority() == priority)
                .filter(recommendation -> intent == null || recommendation.getIntent() == intent)
                .filter(recommendation -> problemType == null || recommendation.getProblemType() == problemType)
                .filter(recommendation -> nmId == null || nmId.equals(recommendation.getNmId()))
                .filter(recommendation -> sourceType == null || recommendation.getSourceType() == sourceType)
                .filter(recommendation -> createdFromTs == null || !recommendation.getCreatedAt().isBefore(createdFromTs))
                .filter(recommendation -> createdToTs == null || !recommendation.getCreatedAt().isAfter(createdToTs))
                .sorted(comparatorFor(normalizedSort))
                .map(this::toResponse)
                .toList();

        int fromIndex = Math.min(normalizedPage * normalizedSize, filtered.size());
        int toIndex = Math.min(fromIndex + normalizedSize, filtered.size());
        int totalPages = filtered.isEmpty() ? 0 : (int) Math.ceil((double) filtered.size() / normalizedSize);

        return new RecommendationListResponse(
                filtered.subList(fromIndex, toIndex),
                normalizedPage,
                normalizedSize,
                filtered.size(),
                totalPages,
                normalizedSort
        );
    }

    public RecommendationResponse getRecommendation(Long userId, Long shopId, Long recommendationId) {
        shopService.getOwnedShopOrThrow(userId, shopId);
        WbRecommendationEntity recommendation = recommendationRepository.findByIdAndShop_ShopId(recommendationId, shopId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Recommendation not found"));
        return toResponse(recommendation);
    }

    @Transactional
    public RecommendationResponse acknowledgeRecommendation(Long userId, Long shopId, Long recommendationId) {
        shopService.getOwnedShopOrThrow(userId, shopId);
        return transitionRecommendation(shopId, recommendationId, RecommendationStatus.OPEN, RecommendationStatus.ACKNOWLEDGED);
    }

    @Transactional
    public RecommendationResponse systemAcknowledgeRecommendation(Long shopId, Long recommendationId) {
        return transitionRecommendation(shopId, recommendationId, RecommendationStatus.OPEN, RecommendationStatus.ACKNOWLEDGED);
    }

    @Transactional
    public RecommendationResponse dismissRecommendation(Long userId, Long shopId, Long recommendationId) {
        shopService.getOwnedShopOrThrow(userId, shopId);
        return transitionRecommendation(shopId, recommendationId, RecommendationStatus.OPEN, RecommendationStatus.DISMISSED);
    }

    @Transactional
    public RecommendationResponse completeRecommendation(Long userId, Long shopId, Long recommendationId) {
        shopService.getOwnedShopOrThrow(userId, shopId);
        return transitionRecommendation(shopId, recommendationId, RecommendationStatus.ACKNOWLEDGED, RecommendationStatus.COMPLETED);
    }

    private RecommendationResponse toResponse(WbRecommendationEntity recommendation) {
        WbCardEntity card = resolveCard(recommendation);
        WbSkuProblemEntity problem = recommendation.getSkuProblem();
        return new RecommendationResponse(
                recommendation.getId(),
                recommendation.getAnalysisRequest() == null ? null : recommendation.getAnalysisRequest().getId(),
                recommendation.getAiRecommendation() == null ? null : recommendation.getAiRecommendation().getId(),
                recommendation.getSourceType(),
                problem == null ? null : problem.getId(),
                recommendation.getProblemType(),
                problem == null ? null : problem.getStatus(),
                recommendation.getNmId(),
                recommendation.getCardId(),
                card == null ? null : card.getTitle(),
                card == null ? null : card.getBrand(),
                card == null ? null : card.getSubjectName(),
                recommendation.getIntent(),
                recommendation.getPriority(),
                recommendation.getRiskLevel(),
                recommendation.getStatus(),
                recommendation.getTitle(),
                recommendation.getSummary(),
                recommendation.getReason(),
                recommendation.getSuggestedAction(),
                recommendation.getLearningInfluenceSummary(),
                defaultInt(recommendation.getLearningSignalCount()),
                defaultInt(recommendation.getLearningConfidenceAdjustment()),
                recommendation.getCompetitorInfluenceSummary(),
                defaultInt(recommendation.getCompetitorSignalStrength()),
                recommendation.getMarketTrendSummary(),
                defaultInt(recommendation.getMarketTrendSignalStrength()),
                recommendation.getMerchandisingDetails(),
                recommendation.getCreatedAt().toString(),
                recommendation.getUpdatedAt().toString(),
                recommendation.getResolvedAt() == null ? null : recommendation.getResolvedAt().toString()
        );
    }

    private WbCardEntity resolveCard(WbRecommendationEntity recommendation) {
        if (recommendation.getCardId() != null) {
            return cardRepository.findById(recommendation.getCardId()).orElse(null);
        }
        if (recommendation.getNmId() == null) {
            return null;
        }
        return cardRepository.findByShop_ShopIdAndNmId(recommendation.getShop().getShopId(), recommendation.getNmId())
                .orElse(null);
    }

    private RecommendationResponse transitionRecommendation(Long shopId,
                                                            Long recommendationId,
                                                            RecommendationStatus expectedStatus,
                                                            RecommendationStatus targetStatus) {
        WbRecommendationEntity recommendation = recommendationRepository.findByIdAndShop_ShopId(recommendationId, shopId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Recommendation not found"));
        if (recommendation.getStatus() != expectedStatus) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Invalid recommendation transition from %s to %s".formatted(recommendation.getStatus(), targetStatus)
            );
        }

        OffsetDateTime now = OffsetDateTime.now();
        recommendation.setStatus(targetStatus);
        recommendation.setUpdatedAt(now);
        recommendation.setResolvedAt(targetStatus == RecommendationStatus.DISMISSED || targetStatus == RecommendationStatus.COMPLETED ? now : null);
        return toResponse(recommendationRepository.save(recommendation));
    }

    private int determineRecommendationCount(WbAiRecommendationEntity aiRecommendation) {
        int findings = safeSize(aiRecommendation.getKeyFindings());
        int reasons = safeSize(aiRecommendation.getReasons());
        int actions = safeSize(aiRecommendation.getSuggestedActions());
        return Math.max(1, Math.max(actions, Math.max(findings, reasons)));
    }

    private int safeSize(List<String> values) {
        return values == null ? 0 : values.size();
    }

    private String pick(List<String> values, int index, String fallback) {
        if (values != null && !values.isEmpty()) {
            if (index < values.size() && values.get(index) != null && !values.get(index).isBlank()) {
                return values.get(index).trim();
            }
            for (String value : values) {
                if (value != null && !value.isBlank()) {
                    return value.trim();
                }
            }
        }
        return fallback == null || fallback.isBlank() ? "Review manually." : fallback.trim();
    }

    private String buildTitle(AiAnalysisIntent intent, String keyFinding, String suggestedAction) {
        String prefix = switch (intent) {
            case INVENTORY_HEALTH -> "Inventory health";
            case SLOW_MOVERS -> "Slow mover";
            case AD_CANDIDATES -> "Ad candidate";
            case SEASONAL_OPPORTUNITIES -> "Seasonal opportunity";
            case SHOP_HEALTH_SUMMARY,
                    TOP_PRIORITIES_TODAY,
                    EXPLAIN_PROBLEM,
                    EXPLAIN_RECOMMENDATION,
                    EXPLAIN_ACTION,
                    WHAT_SHOULD_I_FIX_FIRST -> "Copilot";
        };
        String subject = preferredTitleText(suggestedAction, keyFinding);
        return truncate(prefix + ": " + subject, 255);
    }

    private String buildDedupeKey(AiAnalysisIntent intent, String keyFinding, String suggestedAction) {
        String normalized = intent.name()
                + "|"
                + normalizeForDedupe(keyFinding)
                + "|"
                + normalizeForDedupe(suggestedAction);
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(normalized.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception ex) {
            throw new IllegalStateException("Unable to build recommendation dedupe key", ex);
        }
    }

    private String normalizeForDedupe(String value) {
        if (value == null || value.isBlank()) {
            return "";
        }
        return value.toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", " ")
                .trim()
                .replaceAll("\\s{2,}", " ");
    }

    private String preferredTitleText(String suggestedAction, String keyFinding) {
        if (suggestedAction != null && !suggestedAction.isBlank()) {
            return suggestedAction;
        }
        return keyFinding == null || keyFinding.isBlank() ? "Review recommendation" : keyFinding;
    }

    private String truncate(String value, int maxLength) {
        if (value.length() <= maxLength) {
            return value;
        }
        return value.substring(0, maxLength - 3) + "...";
    }

    private RecommendationPriority resolvePriority(AiAnalysisIntent intent,
                                                   AiRiskLevel riskLevel,
                                                   String keyFinding,
                                                   String reason,
                                                   String suggestedAction) {
        String combinedText = (keyFinding + " " + reason + " " + suggestedAction).toLowerCase(Locale.ROOT);
        if (riskLevel == AiRiskLevel.HIGH
                && (intent == AiAnalysisIntent.INVENTORY_HEALTH
                || combinedText.contains("out of stock")
                || combinedText.contains("stockout")
                || combinedText.contains("zero stock"))) {
            return RecommendationPriority.CRITICAL;
        }
        return switch (riskLevel) {
            case HIGH -> RecommendationPriority.HIGH;
            case MEDIUM -> RecommendationPriority.MEDIUM;
            case LOW -> RecommendationPriority.LOW;
        };
    }

    private RecommendationPriority adjustPriority(RecommendationPriority basePriority, int adjustment) {
        if (adjustment == 0) {
            return basePriority;
        }
        List<RecommendationPriority> order = List.of(
                RecommendationPriority.LOW,
                RecommendationPriority.MEDIUM,
                RecommendationPriority.HIGH,
                RecommendationPriority.CRITICAL
        );
        int index = order.indexOf(basePriority);
        int adjustedIndex = Math.max(0, Math.min(order.size() - 1, index + adjustment));
        return order.get(adjustedIndex);
    }

    private String appendDecisionReason(String reason,
                                        DecisionLearningService.DecisionLearningProfile learningProfile,
                                        DecisionMarketIntelligenceService.DecisionMarketProfile marketProfile,
                                        MerchandisingDecisionService.MerchandisingDecisionProfile merchandisingProfile,
                                        ResearchAugmentationService.ResearchAugmentationBundle researchBundle) {
        String base = reason == null || reason.isBlank() ? "Review this recommendation manually." : reason.trim();
        List<String> suffixes = new ArrayList<>();
        if (learningProfile != null
                && learningProfile.signalCount() > 0
                && learningProfile.influenceSummary() != null
                && !learningProfile.influenceSummary().isBlank()) {
            suffixes.add("Learning influence: " + learningProfile.influenceSummary());
        }
        if (marketProfile != null
                && marketProfile.competitorSignalStrength() > 0
                && marketProfile.competitorInfluenceSummary() != null
                && !marketProfile.competitorInfluenceSummary().isBlank()) {
            suffixes.add("Competitor context: " + marketProfile.competitorInfluenceSummary());
        }
        if (marketProfile != null
                && marketProfile.marketTrendSignalStrength() > 0
                && marketProfile.marketTrendSummary() != null
                && !marketProfile.marketTrendSummary().isBlank()) {
            suffixes.add("Market trend: " + marketProfile.marketTrendSummary());
        }
        if (merchandisingProfile != null
                && merchandisingProfile.signalCount() > 0
                && merchandisingProfile.influenceSummary() != null
                && !merchandisingProfile.influenceSummary().isBlank()) {
            suffixes.add("Merchandising decision: " + merchandisingProfile.influenceSummary());
        }
        if (researchBundle != null
                && researchBundle.hasResearch()
                && researchBundle.researchInfluenceSummary() != null
                && !researchBundle.researchInfluenceSummary().isBlank()) {
            suffixes.add("Approved research: " + researchBundle.researchInfluenceSummary());
        }
        if (suffixes.isEmpty()) {
            return truncate(base, 255);
        }
        return truncate(base + " " + String.join(" ", suffixes), 255);
    }

    private String appendMerchandisingSummary(String summary,
                                              MerchandisingDecisionService.MerchandisingDecisionProfile merchandisingProfile) {
        String base = summary == null || summary.isBlank() ? "Review recommendation impact." : summary.trim();
        if (merchandisingProfile == null || merchandisingProfile.opportunitySummary() == null || merchandisingProfile.opportunitySummary().isBlank()) {
            return truncate(base, 255);
        }
        return truncate(base + " Merchandising: " + merchandisingProfile.opportunitySummary(), 255);
    }

    private Map<String, Object> merchandisingDetails(MerchandisingDecisionService.MerchandisingDecisionProfile merchandisingProfile,
                                                     ResearchAugmentationService.ResearchAugmentationBundle researchBundle,
                                                     StrategyType dominantStrategyType) {
        java.util.LinkedHashMap<String, Object> details = new java.util.LinkedHashMap<>(merchandisingProfile.toMetadata());
        details.put("dominantStrategyType", dominantStrategyType == null ? null : dominantStrategyType.name());
        if (researchBundle != null && researchBundle.hasResearch()) {
            details.put("usedResearchSourceTypes", researchBundle.usedResearchSourceTypes());
            details.put("usedResearchSources", researchBundle.usedResearchSources());
        }
        return details;
    }

    private String buildRecommendationResearchQuery(AiAnalysisIntent intent, String keyFinding, String suggestedAction) {
        return (intent == null ? "" : intent.name().toLowerCase(Locale.ROOT).replace('_', ' '))
                + " merchandising "
                + (keyFinding == null ? "" : keyFinding)
                + " "
                + (suggestedAction == null ? "" : suggestedAction);
    }

    private int defaultInt(Integer value) {
        return value == null ? 0 : value;
    }

    private int priorityWeight(RecommendationPriority priority) {
        return switch (priority) {
            case CRITICAL -> 4;
            case HIGH -> 3;
            case MEDIUM -> 2;
            case LOW -> 1;
        };
    }

    private int sourceWeight(RecommendationSourceType sourceType) {
        if (sourceType == RecommendationSourceType.SKU_PROBLEM) {
            return 2;
        }
        return 1;
    }

    private Comparator<WbRecommendationEntity> comparatorFor(RecommendationSort sort) {
        Comparator<WbRecommendationEntity> byPriority = Comparator.comparing(
                WbRecommendationEntity::getPriority,
                Comparator.comparingInt(this::priorityWeight)
        ).reversed();
        Comparator<WbRecommendationEntity> bySource = Comparator.comparing(
                WbRecommendationEntity::getSourceType,
                Comparator.comparingInt(this::sourceWeight)
        ).reversed();
        Comparator<WbRecommendationEntity> byCreatedAt = Comparator.comparing(WbRecommendationEntity::getCreatedAt, Comparator.reverseOrder());
        Comparator<WbRecommendationEntity> byId = Comparator.comparing(WbRecommendationEntity::getId, Comparator.reverseOrder());

        return switch (sort) {
            case CREATED_AT_DESC -> byCreatedAt.thenComparing(byPriority).thenComparing(bySource).thenComparing(byId);
            case PRIORITY_DESC -> byPriority.thenComparing(bySource).thenComparing(byCreatedAt).thenComparing(byId);
        };
    }

    private OffsetDateTime toCreatedFrom(LocalDate value) {
        return value == null ? null : value.atStartOfDay().atOffset(ZoneOffset.UTC);
    }

    private OffsetDateTime toCreatedTo(LocalDate value) {
        return value == null ? null : value.atTime(LocalTime.MAX).atOffset(ZoneOffset.UTC);
    }
}
