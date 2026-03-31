package com.tuandev.wb_agent_be.domain.dto.recommendation;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.tuandev.wb_agent_be.domain.entity.AiAnalysisIntent;
import com.tuandev.wb_agent_be.domain.entity.AiRiskLevel;
import com.tuandev.wb_agent_be.domain.entity.RecommendationPriority;
import com.tuandev.wb_agent_be.domain.entity.RecommendationSourceType;
import com.tuandev.wb_agent_be.domain.entity.RecommendationStatus;
import com.tuandev.wb_agent_be.domain.entity.SkuProblemStatus;
import com.tuandev.wb_agent_be.domain.entity.SkuProblemType;

import java.util.Map;

public record RecommendationResponse(
        Long id,
        @JsonProperty("analysis_id") Long analysisId,
        @JsonProperty("ai_recommendation_id") Long aiRecommendationId,
        @JsonProperty("source_type") RecommendationSourceType sourceType,
        @JsonProperty("linked_problem_id") Long linkedProblemId,
        @JsonProperty("linked_problem_type") SkuProblemType linkedProblemType,
        @JsonProperty("linked_problem_status") SkuProblemStatus linkedProblemStatus,
        @JsonProperty("nm_id") Long nmId,
        @JsonProperty("card_id") Long cardId,
        @JsonProperty("product_title") String productTitle,
        String brand,
        @JsonProperty("subject_name") String subjectName,
        AiAnalysisIntent intent,
        RecommendationPriority priority,
        @JsonProperty("risk_level") AiRiskLevel riskLevel,
        RecommendationStatus status,
        String title,
        String summary,
        String reason,
        @JsonProperty("suggested_action") String suggestedAction,
        @JsonProperty("learning_influence_summary") String learningInfluenceSummary,
        @JsonProperty("learning_signal_count") int learningSignalCount,
        @JsonProperty("learning_confidence_adjustment") int learningConfidenceAdjustment,
        @JsonProperty("competitor_influence_summary") String competitorInfluenceSummary,
        @JsonProperty("competitor_signal_strength") int competitorSignalStrength,
        @JsonProperty("market_trend_summary") String marketTrendSummary,
        @JsonProperty("market_trend_signal_strength") int marketTrendSignalStrength,
        @JsonProperty("merchandising_details") Map<String, Object> merchandisingDetails,
        @JsonProperty("created_at") String createdAt,
        @JsonProperty("updated_at") String updatedAt,
        @JsonProperty("resolved_at") String resolvedAt
) {
}
