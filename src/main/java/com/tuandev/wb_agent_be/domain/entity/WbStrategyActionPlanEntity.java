package com.tuandev.wb_agent_be.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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

import java.time.OffsetDateTime;

@Entity
@Table(
        name = "wb_strategy_action_plan",
        uniqueConstraints = @UniqueConstraint(
                name = "uq_wb_strategy_action_plan",
                columnNames = {"strategy_id", "action_plan_id"}
        ),
        indexes = {
                @Index(name = "idx_wb_strategy_action_plan_strategy", columnList = "strategy_id, position"),
                @Index(name = "idx_wb_strategy_action_plan_action", columnList = "action_plan_id")
        }
)
@Getter
@Setter
public class WbStrategyActionPlanEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "strategy_id", nullable = false)
    private WbStrategyEntity strategy;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "action_plan_id", nullable = false)
    private WbActionPlanEntity actionPlan;

    @Column(name = "position", nullable = false)
    private Integer position;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;
}
