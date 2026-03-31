package com.tuandev.wb_agent_be.domain.dto.problem;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

public record SkuProblemListResponse(
        List<SkuProblemResponse> items,
        int page,
        int size,
        @JsonProperty("total_elements") long totalElements,
        @JsonProperty("total_pages") int totalPages,
        SkuProblemSort sort
) {
}
