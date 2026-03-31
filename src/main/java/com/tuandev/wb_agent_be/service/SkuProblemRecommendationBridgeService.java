package com.tuandev.wb_agent_be.service;

import com.tuandev.wb_agent_be.domain.entity.AiAnalysisIntent;
import com.tuandev.wb_agent_be.domain.entity.AiRiskLevel;
import com.tuandev.wb_agent_be.domain.entity.RecommendationPriority;
import com.tuandev.wb_agent_be.domain.entity.RecommendationSourceType;
import com.tuandev.wb_agent_be.domain.entity.RecommendationStatus;
import com.tuandev.wb_agent_be.domain.entity.SkuProblemSeverity;
import com.tuandev.wb_agent_be.domain.entity.SkuProblemStatus;
import com.tuandev.wb_agent_be.domain.entity.SkuProblemType;
import com.tuandev.wb_agent_be.domain.entity.WbRecommendationEntity;
import com.tuandev.wb_agent_be.domain.entity.WbShopEntity;
import com.tuandev.wb_agent_be.domain.entity.WbSkuProblemEntity;
import com.tuandev.wb_agent_be.domain.repository.WbRecommendationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.OffsetDateTime;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class SkuProblemRecommendationBridgeService {

    private final WbRecommendationRepository recommendationRepository;

    @Transactional
    public void syncProblemRecommendations(WbShopEntity shop, List<WbSkuProblemEntity> problems) {
        for (WbSkuProblemEntity problem : problems) {
            syncProblemRecommendation(shop, problem);
        }
    }

    @Transactional
    public void syncProblemRecommendation(WbShopEntity shop, WbSkuProblemEntity problem) {
        String dedupeKey = buildDedupeKey(problem);
        Optional<WbRecommendationEntity> existingOpen = recommendationRepository.findFirstByShop_ShopIdAndDedupeKeyAndStatusInOrderByCreatedAtDesc(
                shop.getShopId(),
                dedupeKey,
                List.of(RecommendationStatus.OPEN, RecommendationStatus.ACKNOWLEDGED)
        );
        Optional<WbRecommendationEntity> latest = recommendationRepository.findFirstByShop_ShopIdAndDedupeKeyOrderByCreatedAtDesc(
                shop.getShopId(),
                dedupeKey
        );

        if (problem.getStatus() == SkuProblemStatus.RESOLVED) {
            existingOpen.ifPresent(recommendation -> {
                if (recommendation.getStatus() == RecommendationStatus.OPEN
                        || recommendation.getStatus() == RecommendationStatus.ACKNOWLEDGED) {
                    OffsetDateTime now = OffsetDateTime.now();
                    recommendation.setStatus(RecommendationStatus.COMPLETED);
                    recommendation.setUpdatedAt(now);
                    recommendation.setResolvedAt(now);
                    recommendationRepository.save(recommendation);
                }
            });
            return;
        }

        OffsetDateTime now = OffsetDateTime.now();
        WbRecommendationEntity recommendation = existingOpen.orElseGet(() -> {
            WbRecommendationEntity entity = new WbRecommendationEntity();
            entity.setShop(shop);
            entity.setStatus(RecommendationStatus.OPEN);
            entity.setCreatedAt(now);
            entity.setResolvedAt(null);
            return entity;
        });
        boolean isNew = recommendation.getId() == null;
        if (!isNew && recommendation.getStatus() != RecommendationStatus.OPEN && recommendation.getStatus() != RecommendationStatus.ACKNOWLEDGED) {
            recommendation = new WbRecommendationEntity();
            recommendation.setShop(shop);
            recommendation.setStatus(RecommendationStatus.OPEN);
            recommendation.setCreatedAt(now);
            recommendation.setResolvedAt(null);
            isNew = true;
        }
        if (isNew && latest.isPresent() && latest.get().getResolvedAt() != null) {
            recommendation.setCreatedAt(now);
        }

        recommendation.setSourceType(RecommendationSourceType.SKU_PROBLEM);
        recommendation.setSkuProblem(problem);
        recommendation.setProblemType(problem.getProblemType());
        recommendation.setNmId(problem.getNmId());
        recommendation.setCardId(problem.getCard() == null ? null : problem.getCard().getId());
        recommendation.setAnalysisRequest(null);
        recommendation.setAiRecommendation(null);
        recommendation.setIntent(mapIntent(problem.getProblemType()));
        recommendation.setPriority(mapPriority(problem.getSeverity()));
        recommendation.setRiskLevel(mapRisk(problem.getSeverity()));
        recommendation.setStatus(recommendation.getStatus() == RecommendationStatus.ACKNOWLEDGED
                ? RecommendationStatus.ACKNOWLEDGED
                : RecommendationStatus.OPEN);
        recommendation.setTitle(problemTitle(problem));
        recommendation.setSummary(problemSummary(problem));
        recommendation.setReason(problem.getReason());
        recommendation.setSuggestedAction(problem.getSuggestedAction());
        recommendation.setDedupeKey(dedupeKey);
        recommendation.setLearningInfluenceSummary(null);
        recommendation.setLearningSignalCount(0);
        recommendation.setLearningConfidenceAdjustment(0);
        recommendation.setCompetitorInfluenceSummary(null);
        recommendation.setCompetitorSignalStrength(0);
        recommendation.setMarketTrendSummary(null);
        recommendation.setMarketTrendSignalStrength(0);
        recommendation.setMerchandisingDetails(Map.of(
                "source", "SKU_PROBLEM",
                "problemType", problem.getProblemType().name(),
                "problemScore", problem.getScore(),
                "nmId", problem.getNmId(),
                "suggestedActionType", problem.getSuggestedAction()
        ));
        recommendation.setUpdatedAt(now);
        if (recommendation.getStatus() == RecommendationStatus.OPEN || recommendation.getStatus() == RecommendationStatus.ACKNOWLEDGED) {
            recommendation.setResolvedAt(null);
        }
        recommendationRepository.save(recommendation);
    }

    public String buildDedupeKey(WbSkuProblemEntity problem) {
        String raw = "sku-problem|" + problem.getNmId() + "|" + problem.getProblemType().name();
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(raw.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception exception) {
            return raw.toLowerCase(Locale.ROOT);
        }
    }

    private AiAnalysisIntent mapIntent(SkuProblemType problemType) {
        return switch (problemType) {
            case OUT_OF_STOCK_RISK, HIGH_STOCK_LOW_SALES -> AiAnalysisIntent.INVENTORY_HEALTH;
            case LOW_CONVERSION, SEO_WEAK -> AiAnalysisIntent.SLOW_MOVERS;
            case ADS_BLOCKED_BY_READINESS -> AiAnalysisIntent.AD_CANDIDATES;
            case SEASONAL_MOMENTUM_DROP -> AiAnalysisIntent.SEASONAL_OPPORTUNITIES;
        };
    }

    private RecommendationPriority mapPriority(SkuProblemSeverity severity) {
        return RecommendationPriority.valueOf(severity.name());
    }

    private AiRiskLevel mapRisk(SkuProblemSeverity severity) {
        return switch (severity) {
            case LOW -> AiRiskLevel.LOW;
            case MEDIUM -> AiRiskLevel.MEDIUM;
            case HIGH, CRITICAL -> AiRiskLevel.HIGH;
        };
    }

    private String problemTitle(WbSkuProblemEntity problem) {
        String subject = problem.getCard() == null || problem.getCard().getTitle() == null || problem.getCard().getTitle().isBlank()
                ? "SKU " + problem.getNmId()
                : problem.getCard().getTitle();
        return switch (problem.getProblemType()) {
            case OUT_OF_STOCK_RISK -> "Restore stock coverage for " + subject;
            case HIGH_STOCK_LOW_SALES -> "Investigate weak sell-through for " + subject;
            case LOW_CONVERSION -> "Fix conversion blockers on " + subject;
            case SEO_WEAK -> "Improve listing quality for " + subject;
            case ADS_BLOCKED_BY_READINESS -> "Fix promotion readiness for " + subject;
            case SEASONAL_MOMENTUM_DROP -> "Review seasonal timing for " + subject;
        };
    }

    private String problemSummary(WbSkuProblemEntity problem) {
        return switch (problem.getProblemType()) {
            case OUT_OF_STOCK_RISK -> "Demand is present, but inventory risk is now threatening this SKU.";
            case HIGH_STOCK_LOW_SALES -> "Inventory is building faster than this SKU is converting into sales.";
            case LOW_CONVERSION -> "Traffic exists, but this SKU is failing to convert cleanly.";
            case SEO_WEAK -> "Listing quality is weak enough to hold back discovery or conversion.";
            case ADS_BLOCKED_BY_READINESS -> "Promotion should wait until this SKU clears readiness blockers.";
            case SEASONAL_MOMENTUM_DROP -> "Seasonal momentum is fading and the current posture may need adjustment.";
        };
    }
}
