package com.tuandev.wb_agent_be.domain.dto.learning;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.tuandev.wb_agent_be.domain.entity.LearningScopeType;

import java.util.Map;

public record LearningSummaryResponse(
        Long id,
        @JsonProperty("shop_id") Long shopId,
        @JsonProperty("learning_scope_type") LearningScopeType learningScopeType,
        @JsonProperty("learning_scope_key") String learningScopeKey,
        @JsonProperty("success_count") int successCount,
        @JsonProperty("no_effect_count") int noEffectCount,
        @JsonProperty("negative_count") int negativeCount,
        @JsonProperty("inconclusive_count") int inconclusiveCount,
        @JsonProperty("success_rate") double successRate,
        @JsonProperty("negative_rate") double negativeRate,
        @JsonProperty("avg_delta_summary") Map<String, Object> avgDeltaSummary,
        @JsonProperty("last_evaluated_at") String lastEvaluatedAt,
        @JsonProperty("updated_at") String updatedAt
) {
}
