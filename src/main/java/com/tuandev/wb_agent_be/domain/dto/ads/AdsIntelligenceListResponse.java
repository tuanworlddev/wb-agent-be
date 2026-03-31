package com.tuandev.wb_agent_be.domain.dto.ads;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

public record AdsIntelligenceListResponse(
        List<AdsIntelligenceResponse> items,
        int page,
        int size,
        @JsonProperty("total_elements") long totalElements,
        @JsonProperty("total_pages") int totalPages,
        AdsIntelligenceSort sort
) {
}
