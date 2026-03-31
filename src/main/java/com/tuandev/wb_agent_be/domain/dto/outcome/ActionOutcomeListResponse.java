package com.tuandev.wb_agent_be.domain.dto.outcome;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

public record ActionOutcomeListResponse(
        List<ActionOutcomeResponse> items,
        int page,
        int size,
        @JsonProperty("total_elements") int totalElements,
        @JsonProperty("total_pages") int totalPages
) {
}
