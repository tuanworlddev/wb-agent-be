package com.tuandev.wb_agent_be.domain.dto.seasonal;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.tuandev.wb_agent_be.domain.entity.SeasonalOpportunityType;
import com.tuandev.wb_agent_be.domain.entity.SeasonalTrendDirection;

import java.util.Map;

public record SeasonalOpportunityResponse(
        Long id,
        @JsonProperty("card_id") Long cardId,
        @JsonProperty("nm_id") Long nmId,
        @JsonProperty("product_title") String productTitle,
        @JsonProperty("card_active") boolean cardActive,
        @JsonProperty("seasonal_type") SeasonalOpportunityType seasonalType,
        @JsonProperty("trend_direction") SeasonalTrendDirection trendDirection,
        int score,
        @JsonProperty("reason_summary") String reasonSummary,
        @JsonProperty("suggested_action") String suggestedAction,
        @JsonProperty("supporting_signals") Map<String, Object> supportingSignals,
        @JsonProperty("created_at") String createdAt,
        @JsonProperty("updated_at") String updatedAt
) {
}
