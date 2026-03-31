package com.tuandev.wb_agent_be.domain.dto.inventory;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

public record InventoryRiskListResponse(
        List<InventoryRiskResponse> items,
        int page,
        int size,
        @JsonProperty("total_elements")
        long totalElements,
        @JsonProperty("total_pages")
        int totalPages,
        InventoryRiskSort sort
) {
}
