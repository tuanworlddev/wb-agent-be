package com.tuandev.wb_agent_be.domain.dto.strategy;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.tuandev.wb_agent_be.domain.dto.action.ActionPlanResponse;
import com.tuandev.wb_agent_be.domain.entity.ActionPlanRiskLevel;
import com.tuandev.wb_agent_be.domain.entity.StrategyStatus;
import com.tuandev.wb_agent_be.domain.entity.StrategyTimeHorizon;
import com.tuandev.wb_agent_be.domain.entity.StrategyType;

import java.util.List;
import java.util.Map;

public record StrategyResponse(
        Long id,
        @JsonProperty("shop_id") Long shopId,
        @JsonProperty("strategy_type") StrategyType strategyType,
        String title,
        String summary,
        @JsonProperty("priority_score") int priorityScore,
        @JsonProperty("risk_level") ActionPlanRiskLevel riskLevel,
        @JsonProperty("time_horizon") StrategyTimeHorizon timeHorizon,
        @JsonProperty("focus_products") List<Map<String, Object>> focusProducts,
        @JsonProperty("supporting_signals") Map<String, Object> supportingSignals,
        StrategyStatus status,
        @JsonProperty("action_plans") List<ActionPlanResponse> actionPlans,
        @JsonProperty("created_at") String createdAt,
        @JsonProperty("updated_at") String updatedAt
) {
}
