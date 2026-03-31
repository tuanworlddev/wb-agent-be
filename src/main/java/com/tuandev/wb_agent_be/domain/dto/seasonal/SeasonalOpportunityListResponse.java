package com.tuandev.wb_agent_be.domain.dto.seasonal;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

public record SeasonalOpportunityListResponse(
        List<SeasonalOpportunityResponse> items,
        int page,
        int size,
        @JsonProperty("total_elements") long totalElements,
        @JsonProperty("total_pages") int totalPages,
        SeasonalOpportunitySort sort
) {
}
