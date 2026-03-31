package com.tuandev.wb_agent_be.domain.dto.competitor;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.tuandev.wb_agent_be.domain.entity.CompetitorPricePosition;
import com.tuandev.wb_agent_be.domain.entity.CompetitorStrength;

import java.util.Map;

public record CompetitorInsightResponse(
        Long id,
        @JsonProperty("card_id") Long cardId,
        @JsonProperty("nm_id") Long nmId,
        @JsonProperty("product_title") String productTitle,
        int score,
        @JsonProperty("price_position") CompetitorPricePosition pricePosition,
        @JsonProperty("content_strength") CompetitorStrength contentStrength,
        @JsonProperty("image_strength") CompetitorStrength imageStrength,
        @JsonProperty("review_strength") CompetitorStrength reviewStrength,
        @JsonProperty("gap_summary") String gapSummary,
        @JsonProperty("suggested_improvements") String suggestedImprovements,
        @JsonProperty("supporting_signals") Map<String, Object> supportingSignals,
        @JsonProperty("created_at") String createdAt,
        @JsonProperty("updated_at") String updatedAt
) {
}
