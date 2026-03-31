package com.tuandev.wb_agent_be.domain.dto.ads;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.tuandev.wb_agent_be.domain.entity.AdsCandidateType;
import com.tuandev.wb_agent_be.domain.entity.AdsReadinessLevel;

import java.util.Map;

public record AdsIntelligenceResponse(
        Long id,
        @JsonProperty("card_id") Long cardId,
        @JsonProperty("nm_id") Long nmId,
        @JsonProperty("product_title") String productTitle,
        @JsonProperty("card_active") boolean cardActive,
        @JsonProperty("candidate_type") AdsCandidateType candidateType,
        @JsonProperty("readiness_level") AdsReadinessLevel readinessLevel,
        int score,
        @JsonProperty("reason_summary") String reasonSummary,
        @JsonProperty("suggested_action") String suggestedAction,
        @JsonProperty("supporting_signals") Map<String, Object> supportingSignals,
        @JsonProperty("created_at") String createdAt,
        @JsonProperty("updated_at") String updatedAt
) {
}
