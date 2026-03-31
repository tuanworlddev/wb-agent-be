package com.tuandev.wb_agent_be.domain.dto.research;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.tuandev.wb_agent_be.domain.entity.ResearchIngestionStatus;
import com.tuandev.wb_agent_be.domain.entity.ResearchSourceType;

import java.util.Map;

public record ResearchSourceResponse(
        Long id,
        @JsonProperty("source_type") ResearchSourceType sourceType,
        @JsonProperty("source_reference") String sourceReference,
        String title,
        boolean enabled,
        @JsonProperty("ingestion_status") ResearchIngestionStatus ingestionStatus,
        @JsonProperty("last_content_checksum") String lastContentChecksum,
        @JsonProperty("content_version") Long contentVersion,
        @JsonProperty("chunk_count") long chunkCount,
        @JsonProperty("fetched_at") String fetchedAt,
        @JsonProperty("indexed_at") String indexedAt,
        @JsonProperty("last_error") String lastError,
        @JsonProperty("normalized_metadata") Map<String, Object> normalizedMetadata,
        @JsonProperty("created_by") Long createdBy,
        @JsonProperty("updated_by") Long updatedBy,
        @JsonProperty("created_at") String createdAt,
        @JsonProperty("updated_at") String updatedAt
) {
}
