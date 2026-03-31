package com.tuandev.wb_agent_be.domain.dto.admin;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

public record AdminControlPlaneListResponse(
        List<AdminControlPlaneItemResponse> items,
        @JsonProperty("refreshed_at") String refreshedAt
) {
}
