package com.tuandev.wb_agent_be.domain.dto.admin;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.tuandev.wb_agent_be.domain.entity.ActionExecutionMode;
import com.tuandev.wb_agent_be.domain.entity.ActionPlanRiskLevel;
import com.tuandev.wb_agent_be.domain.entity.AutopilotTier;

public record AdminAutopilotPolicyRiskResolutionResponse(
        @JsonProperty("risk_level") ActionPlanRiskLevel riskLevel,
        @JsonProperty("autopilot_tier") AutopilotTier autopilotTier,
        @JsonProperty("execution_mode") ActionExecutionMode executionMode,
        @JsonProperty("policy_source") String policySource,
        @JsonProperty("policy_reason") String policyReason,
        @JsonProperty("domain_enabled") boolean domainEnabled,
        @JsonProperty("within_auto_execution_ceiling") boolean withinAutoExecutionCeiling
) {
}
