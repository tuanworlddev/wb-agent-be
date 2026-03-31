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
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.OffsetDateTime;
import java.util.Map;

@Entity
@Table(
        name = "wb_learning_summary",
        indexes = {
                @Index(name = "uq_wb_learning_summary_scope", columnList = "shop_id, learning_scope_type, learning_scope_key", unique = true),
                @Index(name = "idx_wb_learning_summary_shop_scope_updated", columnList = "shop_id, learning_scope_type, updated_at"),
                @Index(name = "idx_wb_learning_summary_shop_success_updated", columnList = "shop_id, success_rate, updated_at")
        }
)
@Getter
@Setter
public class WbLearningSummaryEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "shop_id", nullable = false)
    private WbShopEntity shop;

    @Enumerated(EnumType.STRING)
    @Column(name = "learning_scope_type", nullable = false, length = 32)
    private LearningScopeType scopeType;

    @Column(name = "learning_scope_key", nullable = false, length = 128)
    private String scopeKey;

    @Column(name = "success_count", nullable = false)
    private Integer successCount;

    @Column(name = "no_effect_count", nullable = false)
    private Integer noEffectCount;

    @Column(name = "negative_count", nullable = false)
    private Integer negativeCount;

    @Column(name = "inconclusive_count", nullable = false)
    private Integer inconclusiveCount;

    @Column(name = "success_rate", nullable = false)
    private Double successRate;

    @Column(name = "negative_rate", nullable = false)
    private Double negativeRate;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "avg_delta_summary", nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> avgDeltaSummary;

    @Column(name = "last_evaluated_at")
    private OffsetDateTime lastEvaluatedAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;
}
