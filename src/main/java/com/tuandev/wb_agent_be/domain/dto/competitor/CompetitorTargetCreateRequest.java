package com.tuandev.wb_agent_be.domain.dto.competitor;

import com.fasterxml.jackson.annotation.JsonProperty;

public record CompetitorTargetCreateRequest(
        @JsonProperty("seller_card_id") Long sellerCardId,
        @JsonProperty("seller_nm_id") Long sellerNmId,
        @JsonProperty("competitor_nm_id") Long competitorNmId,
        @JsonProperty("competitor_url") String competitorUrl,
        @JsonProperty("keyword_label") String keywordLabel,
        @JsonProperty("category_label") String categoryLabel
) {
}
