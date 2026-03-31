package com.tuandev.wb_agent_be.domain.dto.ai;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.tuandev.wb_agent_be.domain.entity.AiAnalysisIntent;
import com.tuandev.wb_agent_be.domain.entity.AiRiskLevel;

import java.util.List;

public record AiAnalysisResponse(
        Long analysisId,
        AiAnalysisIntent intent,
        String summary,
        @JsonProperty("key_findings") List<String> keyFindings,
        List<String> reasons,
        @JsonProperty("suggested_actions") List<String> suggestedActions,
        @JsonProperty("risk_level") AiRiskLevel riskLevel,
        String generatedAt,
        @JsonProperty("used_research_sources") List<String> usedResearchSources
) {
}
