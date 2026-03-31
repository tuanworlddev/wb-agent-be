package com.tuandev.wb_agent_be.domain.dto.action;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.tuandev.wb_agent_be.domain.entity.ActionPlanIntent;
import com.tuandev.wb_agent_be.domain.entity.ActionPlanRiskLevel;
import com.tuandev.wb_agent_be.domain.entity.ActionPlanSourceType;
import com.tuandev.wb_agent_be.domain.entity.ActionPlanStatus;
import com.tuandev.wb_agent_be.domain.entity.ActionTargetType;
import com.tuandev.wb_agent_be.domain.entity.ActionType;
import com.tuandev.wb_agent_be.domain.entity.ActionExecutionMode;

import java.util.Map;

public record ActionPlanResponse(
        Long id,
        @JsonProperty("shop_id") Long shopId,
        @JsonProperty("source_type") ActionPlanSourceType sourceType,
        ActionPlanIntent intent,
        @JsonProperty("action_type") ActionType actionType,
        @JsonProperty("target_type") ActionTargetType targetType,
        @JsonProperty("target_id") Long targetId,
        String title,
        @JsonProperty("reason_summary") String reasonSummary,
        @JsonProperty("proposed_payload") Map<String, Object> proposedPayload,
        @JsonProperty("risk_level") ActionPlanRiskLevel riskLevel,
        ActionPlanStatus status,
        @JsonProperty("execution_mode") ActionExecutionMode executionMode,
        @JsonProperty("failure_reason") String failureReason,
        @JsonProperty("created_at") String createdAt,
        @JsonProperty("updated_at") String updatedAt,
        @JsonProperty("approved_at") String approvedAt,
        @JsonProperty("approved_by_user_id") Long approvedByUserId,
        @JsonProperty("executed_at") String executedAt,
        @JsonProperty("linked_recommendation_id") Long linkedRecommendationId,
        @JsonProperty("linked_recommendation_intent") String linkedRecommendationIntent,
        @JsonProperty("linked_problem_id") Long linkedProblemId,
        @JsonProperty("linked_problem_type") String linkedProblemType,
        @JsonProperty("linked_problem_status") String linkedProblemStatus,
        @JsonProperty("linked_strategy_id") Long linkedStrategyId,
        @JsonProperty("linked_strategy_type") String linkedStrategyType,
        @JsonProperty("strategy_position") Integer strategyPosition,
        @JsonProperty("nm_id") Long nmId,
        @JsonProperty("card_id") Long cardId,
        @JsonProperty("product_title") String productTitle,
        String brand,
        @JsonProperty("subject_name") String subjectName,
        @JsonProperty("execution_details") Map<String, Object> executionDetails,
        @JsonProperty("policy_details") Map<String, Object> policyDetails,
        @JsonProperty("planning_details") Map<String, Object> planningDetails,
        @JsonProperty("context_details") Map<String, Object> contextDetails
) {
}
