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
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.OffsetDateTime;
import java.util.Map;

@Entity
@Table(
        name = "wb_competitor_insight",
        uniqueConstraints = @UniqueConstraint(
                name = "uq_wb_competitor_insight_shop_nm",
                columnNames = {"shop_id", "nm_id"}
        ),
        indexes = {
                @Index(name = "idx_wb_competitor_insight_shop_score", columnList = "shop_id, score"),
                @Index(name = "idx_wb_competitor_insight_shop_price", columnList = "shop_id, price_position, score"),
                @Index(name = "idx_wb_competitor_insight_shop_content", columnList = "shop_id, content_strength, score"),
                @Index(name = "idx_wb_competitor_insight_shop_updated", columnList = "shop_id, updated_at")
        }
)
@Getter
@Setter
public class WbCompetitorInsightEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "shop_id", nullable = false)
    private WbShopEntity shop;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "card_id", nullable = false)
    private WbCardEntity card;

    @Column(name = "nm_id", nullable = false)
    private Long nmId;

    @Column(name = "product_title", nullable = false, length = 500)
    private String productTitle;

    @Column(name = "score", nullable = false)
    private Integer score;

    @Enumerated(EnumType.STRING)
    @Column(name = "price_position", nullable = false, length = 32)
    private CompetitorPricePosition pricePosition;

    @Enumerated(EnumType.STRING)
    @Column(name = "content_strength", nullable = false, length = 32)
    private CompetitorStrength contentStrength;

    @Enumerated(EnumType.STRING)
    @Column(name = "image_strength", nullable = false, length = 32)
    private CompetitorStrength imageStrength;

    @Enumerated(EnumType.STRING)
    @Column(name = "review_strength", nullable = false, length = 32)
    private CompetitorStrength reviewStrength;

    @Column(name = "gap_summary", nullable = false, columnDefinition = "TEXT")
    private String gapSummary;

    @Column(name = "suggested_improvements", nullable = false, columnDefinition = "TEXT")
    private String suggestedImprovements;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "supporting_signals", columnDefinition = "jsonb")
    private Map<String, Object> supportingSignals;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;
}
