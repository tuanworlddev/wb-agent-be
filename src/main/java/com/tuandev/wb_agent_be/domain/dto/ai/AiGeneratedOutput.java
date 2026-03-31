package com.tuandev.wb_agent_be.domain.dto.ai;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.tuandev.wb_agent_be.domain.entity.AiRiskLevel;

import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public record AiGeneratedOutput(
        String summary,
        @JsonProperty("key_findings") List<String> keyFindings,
        List<String> reasons,
        @JsonProperty("suggested_actions") List<String> suggestedActions,
        @JsonProperty("risk_level") AiRiskLevel riskLevel
) {
}
