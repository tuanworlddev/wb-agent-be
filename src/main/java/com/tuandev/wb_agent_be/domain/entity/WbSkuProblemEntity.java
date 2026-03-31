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
        name = "wb_sku_problem",
        uniqueConstraints = @UniqueConstraint(
                name = "uq_wb_sku_problem_shop_nm_type",
                columnNames = {"shop_id", "nm_id", "problem_type"}
        ),
        indexes = {
                @Index(name = "idx_wb_sku_problem_shop_status_score", columnList = "shop_id, status, score"),
                @Index(name = "idx_wb_sku_problem_shop_severity_score", columnList = "shop_id, severity, score"),
                @Index(name = "idx_wb_sku_problem_shop_type_score", columnList = "shop_id, problem_type, score"),
                @Index(name = "idx_wb_sku_problem_shop_updated", columnList = "shop_id, updated_at")
        }
)
@Getter
@Setter
public class WbSkuProblemEntity {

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

    @Enumerated(EnumType.STRING)
    @Column(name = "problem_type", nullable = false, length = 64)
    private SkuProblemType problemType;

    @Enumerated(EnumType.STRING)
    @Column(name = "severity", nullable = false, length = 16)
    private SkuProblemSeverity severity;

    @Column(name = "score", nullable = false)
    private Integer score;

    @Column(name = "title", nullable = false, length = 255)
    private String title;

    @Column(name = "summary", nullable = false, columnDefinition = "TEXT")
    private String summary;

    @Column(name = "reason", nullable = false, columnDefinition = "TEXT")
    private String reason;

    @Column(name = "suggested_action", nullable = false, length = 64)
    private String suggestedAction;

    @Column(name = "source_window_start_date")
    private LocalDate sourceWindowStartDate;

    @Column(name = "source_window_end_date")
    private LocalDate sourceWindowEndDate;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "signals", columnDefinition = "jsonb")
    private Map<String, Object> signals;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private SkuProblemStatus status;

    @Column(name = "first_detected_at", nullable = false)
    private OffsetDateTime firstDetectedAt;

    @Column(name = "last_detected_at", nullable = false)
    private OffsetDateTime lastDetectedAt;

    @Column(name = "resolved_at")
    private OffsetDateTime resolvedAt;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;
}
