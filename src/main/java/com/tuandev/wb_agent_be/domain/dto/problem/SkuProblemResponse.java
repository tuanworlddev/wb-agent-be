package com.tuandev.wb_agent_be.domain.dto.problem;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.tuandev.wb_agent_be.domain.entity.SkuProblemSeverity;
import com.tuandev.wb_agent_be.domain.entity.SkuProblemStatus;
import com.tuandev.wb_agent_be.domain.entity.SkuProblemType;

import java.util.Map;

public record SkuProblemResponse(
        Long id,
        @JsonProperty("shop_id") Long shopId,
        @JsonProperty("card_id") Long cardId,
        @JsonProperty("nm_id") Long nmId,
        @JsonProperty("problem_type") SkuProblemType problemType,
        SkuProblemSeverity severity,
        int score,
        String title,
        String summary,
        String reason,
        @JsonProperty("suggested_action") String suggestedAction,
        @JsonProperty("source_window_start_date") String sourceWindowStartDate,
        @JsonProperty("source_window_end_date") String sourceWindowEndDate,
        Map<String, Object> signals,
        SkuProblemStatus status,
        @JsonProperty("first_detected_at") String firstDetectedAt,
        @JsonProperty("last_detected_at") String lastDetectedAt,
        @JsonProperty("resolved_at") String resolvedAt,
        @JsonProperty("created_at") String createdAt,
        @JsonProperty("updated_at") String updatedAt,
        @JsonProperty("product_title") String productTitle,
        @JsonProperty("card_active") boolean cardActive,
        String brand,
        @JsonProperty("subject_name") String subjectName,
        @JsonProperty("related_recommendation") RelatedRecommendation relatedRecommendation
) {
    public record RelatedRecommendation(
            Long id,
            String status,
            String priority,
            String title
    ) {
    }
}
