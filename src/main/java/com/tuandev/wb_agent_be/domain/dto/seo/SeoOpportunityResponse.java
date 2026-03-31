package com.tuandev.wb_agent_be.domain.dto.seo;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.tuandev.wb_agent_be.domain.entity.SeoOpportunityType;

import java.util.Map;

public record SeoOpportunityResponse(
        Long id,
        @JsonProperty("card_id") Long cardId,
        @JsonProperty("nm_id") Long nmId,
        @JsonProperty("product_title") String productTitle,
        @JsonProperty("card_active") boolean cardActive,
        @JsonProperty("opportunity_type") SeoOpportunityType opportunityType,
        int score,
        @JsonProperty("reason_summary") String reasonSummary,
        @JsonProperty("suggested_optimization_focus") String suggestedOptimizationFocus,
        Map<String, Object> signals,
        @JsonProperty("created_at") String createdAt,
        @JsonProperty("updated_at") String updatedAt
) {
}
