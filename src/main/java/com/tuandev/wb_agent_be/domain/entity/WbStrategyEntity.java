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
import java.util.List;
import java.util.Map;

@Entity
@Table(
        name = "wb_strategy",
        indexes = {
                @Index(name = "idx_wb_strategy_shop_priority", columnList = "shop_id, priority_score, created_at"),
                @Index(name = "idx_wb_strategy_shop_status_priority", columnList = "shop_id, status, priority_score, created_at"),
                @Index(name = "idx_wb_strategy_shop_type_status", columnList = "shop_id, strategy_type, status, created_at")
        }
)
@Getter
@Setter
public class WbStrategyEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "shop_id", nullable = false)
    private WbShopEntity shop;

    @Enumerated(EnumType.STRING)
    @Column(name = "strategy_type", nullable = false, length = 32)
    private StrategyType strategyType;

    @Column(name = "title", nullable = false, length = 255)
    private String title;

    @Column(name = "summary", nullable = false, columnDefinition = "TEXT")
    private String summary;

    @Column(name = "priority_score", nullable = false)
    private Integer priorityScore;

    @Enumerated(EnumType.STRING)
    @Column(name = "risk_level", nullable = false, length = 16)
    private ActionPlanRiskLevel riskLevel;

    @Enumerated(EnumType.STRING)
    @Column(name = "time_horizon", nullable = false, length = 16)
    private StrategyTimeHorizon timeHorizon;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "focus_products", nullable = false, columnDefinition = "jsonb")
    private List<Map<String, Object>> focusProducts;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "supporting_signals", nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> supportingSignals;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private StrategyStatus status;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;
}
