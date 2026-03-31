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

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Map;

@Entity
@Table(
        name = "wb_seasonal_opportunity",
        uniqueConstraints = @UniqueConstraint(
                name = "uq_wb_seasonal_opportunity_shop_nm",
                columnNames = {"shop_id", "nm_id"}
        ),
        indexes = {
                @Index(name = "idx_wb_seasonal_opportunity_shop_score", columnList = "shop_id, score"),
                @Index(name = "idx_wb_seasonal_opportunity_shop_type_score", columnList = "shop_id, seasonal_type, score"),
                @Index(name = "idx_wb_seasonal_opportunity_shop_trend_score", columnList = "shop_id, trend_direction, score"),
                @Index(name = "idx_wb_seasonal_opportunity_shop_active_score", columnList = "shop_id, card_active, score"),
                @Index(name = "idx_wb_seasonal_opportunity_shop_updated", columnList = "shop_id, updated_at")
        }
)
@Getter
@Setter
public class WbSeasonalOpportunityEntity {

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

    @Column(name = "card_active", nullable = false)
    private Boolean cardActive;

    @Enumerated(EnumType.STRING)
    @Column(name = "seasonal_type", nullable = false, length = 64)
    private SeasonalOpportunityType seasonalType;

    @Enumerated(EnumType.STRING)
    @Column(name = "trend_direction", nullable = false, length = 16)
    private SeasonalTrendDirection trendDirection;

    @Column(name = "score", nullable = false)
    private Integer score;

    @Column(name = "reason_summary", nullable = false, columnDefinition = "TEXT")
    private String reasonSummary;

    @Column(name = "suggested_action", nullable = false, columnDefinition = "TEXT")
    private String suggestedAction;

    @Column(name = "selected_start_date")
    private LocalDate selectedStartDate;

    @Column(name = "selected_end_date")
    private LocalDate selectedEndDate;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "supporting_signals", columnDefinition = "jsonb")
    private Map<String, Object> supportingSignals;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;
}
