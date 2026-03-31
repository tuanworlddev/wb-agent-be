package com.tuandev.wb_agent_be.domain.dto.learning;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

public record LearningSummaryListResponse(
        @JsonProperty("shop_id") Long shopId,
        List<LearningSummaryResponse> items,
        int page,
        int size,
        @JsonProperty("total_elements") int totalElements,
        @JsonProperty("total_pages") int totalPages,
        @JsonProperty("refreshed_at") String refreshedAt
) {
}
