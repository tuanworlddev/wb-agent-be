package com.tuandev.wb_agent_be.domain.dto.problem;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;
import java.util.Map;

public record SkuProblemSummaryResponse(
        @JsonProperty("total_open_problems") long totalOpenProblems,
        @JsonProperty("counts_by_severity") Map<String, Long> countsBySeverity,
        @JsonProperty("counts_by_problem_type") Map<String, Long> countsByProblemType,
        @JsonProperty("top_critical_items") List<SkuProblemResponse> topCriticalItems
) {
}
