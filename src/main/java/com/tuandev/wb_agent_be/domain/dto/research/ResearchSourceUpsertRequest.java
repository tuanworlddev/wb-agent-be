package com.tuandev.wb_agent_be.domain.dto.research;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.tuandev.wb_agent_be.domain.entity.ResearchSourceType;

import java.util.Map;

public record ResearchSourceUpsertRequest(
        @JsonProperty("source_type") ResearchSourceType sourceType,
        @JsonProperty("source_reference") String sourceReference,
        String title,
        Boolean enabled,
        Map<String, Object> metadata
) {
}
