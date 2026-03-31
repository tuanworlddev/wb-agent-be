package com.tuandev.wb_agent_be.domain.dto.recommendation;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

public record RecommendationListResponse(
        List<RecommendationResponse> items,
        int page,
        int size,
        @JsonProperty("total_elements") long totalElements,
        @JsonProperty("total_pages") int totalPages,
        RecommendationSort sort
) {
}
