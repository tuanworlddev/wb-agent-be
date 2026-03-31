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
        name = "wb_action_plan",
        indexes = {
                @Index(name = "idx_wb_action_plan_shop_created", columnList = "shop_id, created_at"),
                @Index(name = "idx_wb_action_plan_shop_status_created", columnList = "shop_id, status, created_at"),
                @Index(name = "idx_wb_action_plan_shop_action_created", columnList = "shop_id, action_type, created_at"),
                @Index(name = "idx_wb_action_plan_shop_intent_created", columnList = "shop_id, intent, created_at")
        }
)
@Getter
@Setter
public class WbActionPlanEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "shop_id", nullable = false)
    private WbShopEntity shop;

    @Enumerated(EnumType.STRING)
    @Column(name = "source_type", nullable = false, length = 32)
    private ActionPlanSourceType sourceType;

    @Enumerated(EnumType.STRING)
    @Column(name = "intent", nullable = false, length = 64)
    private ActionPlanIntent intent;

    @Enumerated(EnumType.STRING)
    @Column(name = "action_type", nullable = false, length = 64)
    private ActionType actionType;

    @Enumerated(EnumType.STRING)
    @Column(name = "target_type", nullable = false, length = 64)
    private ActionTargetType targetType;

    @Column(name = "target_id")
    private Long targetId;

    @Column(name = "title", nullable = false, length = 255)
    private String title;

    @Column(name = "reason_summary", nullable = false, columnDefinition = "TEXT")
    private String reasonSummary;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "proposed_payload", nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> proposedPayload;

    @Enumerated(EnumType.STRING)
    @Column(name = "risk_level", nullable = false, length = 16)
    private ActionPlanRiskLevel riskLevel;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    private ActionPlanStatus status;

    @Enumerated(EnumType.STRING)
    @Column(name = "execution_mode", nullable = false)
    private ActionExecutionMode executionMode = ActionExecutionMode.MANUAL_ONLY;

    @Column(name = "failure_reason")
    private String failureReason;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    @Column(name = "approved_at")
    private OffsetDateTime approvedAt;

    @Column(name = "approved_by_user_id")
    private Long approvedByUserId;

    @Column(name = "executed_at")
    private OffsetDateTime executedAt;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "execution_details", columnDefinition = "jsonb")
    private Map<String, Object> executionDetails;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "policy_details", nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> policyDetails = Map.of();

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "planning_details", nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> planningDetails = Map.of();

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "context_details", nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> contextDetails = Map.of();
}
