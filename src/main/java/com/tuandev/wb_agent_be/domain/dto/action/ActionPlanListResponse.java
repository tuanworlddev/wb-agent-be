package com.tuandev.wb_agent_be.domain.dto.action;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;

public record ActionPlanListResponse(
        List<ActionPlanResponse> items,
        int page,
        int size,
        @JsonProperty("total_elements") int totalElements,
        @JsonProperty("total_pages") int totalPages,
        ActionPlanSort sort
) {
}
