package com.tuandev.wb_agent_be.domain.dto.copilot;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.tuandev.wb_agent_be.domain.entity.AiAnalysisIntent;
import com.tuandev.wb_agent_be.domain.entity.AiRiskLevel;

import java.util.List;

public record CopilotAskResponse(
        Long analysisId,
        AiAnalysisIntent intent,
        String question,
        String summary,
        @JsonProperty("top_issues") List<String> topIssues,
        @JsonProperty("why_this_matters") List<String> whyThisMatters,
        @JsonProperty("suggested_next_actions") List<String> suggestedNextActions,
        @JsonProperty("risk_level") AiRiskLevel riskLevel,
        String generatedAt,
        @JsonProperty("used_research_sources") List<String> usedResearchSources,
        @JsonProperty("linked_problems") List<CopilotLinkedItemResponse> linkedProblems,
        @JsonProperty("linked_recommendations") List<CopilotLinkedItemResponse> linkedRecommendations,
        @JsonProperty("linked_actions") List<CopilotLinkedItemResponse> linkedActions,
        @JsonProperty("linked_strategies") List<CopilotLinkedItemResponse> linkedStrategies
) {
}
