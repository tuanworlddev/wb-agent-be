package com.tuandev.wb_agent_be.domain.dto.inventory;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.tuandev.wb_agent_be.domain.entity.InventoryRiskLevel;
import com.tuandev.wb_agent_be.domain.entity.InventoryRiskType;

import java.util.Map;

public record InventoryRiskResponse(
        @JsonProperty("card_id") Long cardId,
        @JsonProperty("nm_id") Long nmId,
        @JsonProperty("product_title") String productTitle,
        @JsonProperty("card_active") boolean cardActive,
        @JsonProperty("risk_type") InventoryRiskType riskType,
        @JsonProperty("risk_level") InventoryRiskLevel riskLevel,
        int score,
        @JsonProperty("reason_summary") String reasonSummary,
        @JsonProperty("suggested_action") String suggestedAction,
        @JsonProperty("last_synced_at") String lastSyncedAt,
        @JsonProperty("supporting_signals") Map<String, Object> supportingSignals
) {
}
