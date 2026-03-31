package com.tuandev.wb_agent_be.domain.dto.outcome;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.tuandev.wb_agent_be.domain.entity.ActionOutcomeEvaluationResult;
import com.tuandev.wb_agent_be.domain.entity.ActionOutcomeReevaluationStatus;
import com.tuandev.wb_agent_be.domain.entity.ActionType;

import java.util.Map;

public record ActionOutcomeResponse(
        Long id,
        @JsonProperty("action_plan_id") Long actionPlanId,
        @JsonProperty("shop_id") Long shopId,
        @JsonProperty("nm_id") Long nmId,
        @JsonProperty("action_type") ActionType actionType,
        @JsonProperty("before_metrics") Map<String, Object> beforeMetrics,
        @JsonProperty("after_metrics") Map<String, Object> afterMetrics,
        @JsonProperty("delta_metrics") Map<String, Object> deltaMetrics,
        @JsonProperty("evaluation_result") ActionOutcomeEvaluationResult evaluationResult,
        @JsonProperty("evaluation_reason") String evaluationReason,
        @JsonProperty("measured_from") String measuredFrom,
        @JsonProperty("measured_to") String measuredTo,
        @JsonProperty("evaluated_at") String evaluatedAt,
        @JsonProperty("reevaluation_due_at") String reevaluationDueAt,
        @JsonProperty("reevaluation_status") ActionOutcomeReevaluationStatus reevaluationStatus,
        @JsonProperty("reevaluation_attempted_at") String reevaluationAttemptedAt,
        @JsonProperty("reevaluation_result") ActionOutcomeEvaluationResult reevaluationResult,
        @JsonProperty("reevaluation_reason") String reevaluationReason,
        @JsonProperty("reevaluation_metrics") Map<String, Object> reevaluationMetrics,
        @JsonProperty("reevaluation_delta_metrics") Map<String, Object> reevaluationDeltaMetrics,
        @JsonProperty("created_at") String createdAt
) {
}
