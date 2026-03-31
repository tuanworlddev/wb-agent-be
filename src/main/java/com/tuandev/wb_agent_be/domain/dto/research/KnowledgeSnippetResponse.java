package com.tuandev.wb_agent_be.domain.dto.research;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.tuandev.wb_agent_be.domain.entity.ResearchSourceType;

import java.util.Map;

public record KnowledgeSnippetResponse(
        @JsonProperty("source_id") Long sourceId,
        @JsonProperty("source_type") ResearchSourceType sourceType,
        String title,
        @JsonProperty("source_reference") String sourceReference,
        @JsonProperty("chunk_index") int chunkIndex,
        @JsonProperty("chunk_text") String chunkText,
        @JsonProperty("normalized_metadata") Map<String, Object> normalizedMetadata
) {
}
