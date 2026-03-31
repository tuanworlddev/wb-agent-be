package com.tuandev.wb_agent_be.domain.dto.research;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

public record ResearchSourceListResponse(
        List<ResearchSourceResponse> items,
        @JsonProperty("refreshed_at") String refreshedAt
) {
}
