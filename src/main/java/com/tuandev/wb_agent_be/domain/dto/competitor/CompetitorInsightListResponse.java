package com.tuandev.wb_agent_be.domain.dto.competitor;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

public record CompetitorInsightListResponse(
        List<CompetitorInsightResponse> items,
        int page,
        int size,
        @JsonProperty("total_elements") long totalElements,
        @JsonProperty("total_pages") int totalPages,
        CompetitorInsightSort sort
) {
}
