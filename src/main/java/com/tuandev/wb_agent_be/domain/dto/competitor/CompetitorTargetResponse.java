package com.tuandev.wb_agent_be.domain.dto.competitor;

import com.fasterxml.jackson.annotation.JsonProperty;

public record CompetitorTargetResponse(
        Long id,
        @JsonProperty("seller_card_id") Long sellerCardId,
        @JsonProperty("seller_nm_id") Long sellerNmId,
        @JsonProperty("competitor_nm_id") Long competitorNmId,
        @JsonProperty("competitor_url") String competitorUrl,
        @JsonProperty("keyword_label") String keywordLabel,
        @JsonProperty("category_label") String categoryLabel,
        @JsonProperty("is_active") boolean isActive,
        @JsonProperty("created_at") String createdAt,
        @JsonProperty("updated_at") String updatedAt
) {
}
