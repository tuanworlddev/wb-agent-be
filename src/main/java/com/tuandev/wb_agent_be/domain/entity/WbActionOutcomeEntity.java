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
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.OffsetDateTime;
import java.util.Map;

@Entity
@Table(
        name = "wb_action_outcome",
        indexes = {
                @Index(name = "uq_wb_action_outcome_action_plan", columnList = "action_plan_id", unique = true),
                @Index(name = "idx_wb_action_outcome_shop_created", columnList = "shop_id, created_at"),
                @Index(name = "idx_wb_action_outcome_shop_action_created", columnList = "shop_id, action_type, created_at"),
                @Index(name = "idx_wb_action_outcome_shop_result_created", columnList = "shop_id, evaluation_result, created_at")
        }
)
@Getter
@Setter
public class WbActionOutcomeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "action_plan_id", nullable = false)
    private WbActionPlanEntity actionPlan;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "shop_id", nullable = false)
    private WbShopEntity shop;

    @Column(name = "nm_id")
    private Long nmId;

    @Enumerated(EnumType.STRING)
    @Column(name = "action_type", nullable = false, length = 64)
    private ActionType actionType;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "before_metrics", nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> beforeMetrics;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "after_metrics", columnDefinition = "jsonb")
    private Map<String, Object> afterMetrics;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "delta_metrics", nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> deltaMetrics;

    @Enumerated(EnumType.STRING)
    @Column(name = "evaluation_result", nullable = false, length = 32)
    private ActionOutcomeEvaluationResult evaluationResult;

    @Column(name = "evaluation_reason", nullable = false, columnDefinition = "TEXT")
    private String evaluationReason;

    @Column(name = "measured_from", nullable = false)
    private OffsetDateTime measuredFrom;

    @Column(name = "measured_to")
    private OffsetDateTime measuredTo;

    @Column(name = "evaluated_at", nullable = false)
    private OffsetDateTime evaluatedAt;

    @Column(name = "reevaluation_due_at")
    private OffsetDateTime reevaluationDueAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "reevaluation_status", nullable = false, length = 32)
    private ActionOutcomeReevaluationStatus reevaluationStatus = ActionOutcomeReevaluationStatus.NONE;

    @Column(name = "reevaluation_attempted_at")
    private OffsetDateTime reevaluationAttemptedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "reevaluation_result", length = 32)
    private ActionOutcomeEvaluationResult reevaluationResult;

    @Column(name = "reevaluation_reason", columnDefinition = "TEXT")
    private String reevaluationReason;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "reevaluation_metrics", columnDefinition = "jsonb")
    private Map<String, Object> reevaluationMetrics;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "reevaluation_delta_metrics", columnDefinition = "jsonb")
    private Map<String, Object> reevaluationDeltaMetrics;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    @PrePersist
    void applyDefaults() {
        if (reevaluationStatus == null) {
            reevaluationStatus = ActionOutcomeReevaluationStatus.NONE;
        }
    }
}
