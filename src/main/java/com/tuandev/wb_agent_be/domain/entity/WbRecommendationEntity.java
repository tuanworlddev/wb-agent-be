package com.tuandev.wb_agent_be.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.time.OffsetDateTime;

@Entity
@Table(
        name = "wb_recommendation",
        indexes = {
                @Index(name = "idx_wb_recommendation_shop_created", columnList = "shop_id, created_at"),
                @Index(name = "idx_wb_recommendation_shop_status_created", columnList = "shop_id, status, created_at"),
                @Index(name = "idx_wb_recommendation_shop_priority_created", columnList = "shop_id, priority, created_at"),
                @Index(name = "idx_wb_recommendation_shop_intent_created", columnList = "shop_id, intent, created_at"),
                @Index(name = "idx_wb_recommendation_shop_dedupe_status", columnList = "shop_id, dedupe_key, status")
        }
)
@Getter
@Setter
public class WbRecommendationEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "shop_id", nullable = false)
    private WbShopEntity shop;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "analysis_request_id")
    private WbAiAnalysisRequestEntity analysisRequest;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "ai_recommendation_id")
    private WbAiRecommendationEntity aiRecommendation;

    @Enumerated(EnumType.STRING)
    @Column(name = "source_type", nullable = false, length = 32)
    private RecommendationSourceType sourceType = RecommendationSourceType.AI_ANALYSIS;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "sku_problem_id")
    private WbSkuProblemEntity skuProblem;

    @Enumerated(EnumType.STRING)
    @Column(name = "intent", nullable = false, length = 64)
    private AiAnalysisIntent intent;

    @Enumerated(EnumType.STRING)
    @Column(name = "priority", nullable = false, length = 16)
    private RecommendationPriority priority;

    @Enumerated(EnumType.STRING)
    @Column(name = "risk_level", nullable = false, length = 16)
    private AiRiskLevel riskLevel;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private RecommendationStatus status;

    @Column(name = "title", nullable = false, length = 255)
    private String title;

    @Column(name = "summary", nullable = false)
    private String summary;

    @Column(name = "reason", nullable = false)
    private String reason;

    @Column(name = "suggested_action", nullable = false)
    private String suggestedAction;

    @Column(name = "dedupe_key", nullable = false, length = 128)
    private String dedupeKey;

    @Enumerated(EnumType.STRING)
    @Column(name = "problem_type", length = 64)
    private SkuProblemType problemType;

    @Column(name = "nm_id")
    private Long nmId;

    @Column(name = "card_id")
    private Long cardId;

    @Column(name = "learning_influence_summary", columnDefinition = "TEXT")
    private String learningInfluenceSummary;

    @Column(name = "learning_signal_count", nullable = false)
    private Integer learningSignalCount = 0;

    @Column(name = "learning_confidence_adjustment", nullable = false)
    private Integer learningConfidenceAdjustment = 0;

    @Column(name = "competitor_influence_summary", columnDefinition = "TEXT")
    private String competitorInfluenceSummary;

    @Column(name = "competitor_signal_strength", nullable = false)
    private Integer competitorSignalStrength = 0;

    @Column(name = "market_trend_summary", columnDefinition = "TEXT")
    private String marketTrendSummary;

    @Column(name = "market_trend_signal_strength", nullable = false)
    private Integer marketTrendSignalStrength = 0;

    @Column(name = "merchandising_details", nullable = false, columnDefinition = "jsonb")
    private java.util.Map<String, Object> merchandisingDetails = java.util.Map.of();

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    @Column(name = "resolved_at")
    private OffsetDateTime resolvedAt;
}
