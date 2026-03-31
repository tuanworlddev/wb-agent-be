package com.tuandev.wb_agent_be.domain.dto.admin;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.tuandev.wb_agent_be.domain.entity.ActionType;

import java.util.List;

public record AdminAutopilotPolicyActionResponse(
        @JsonProperty("action_type") ActionType actionType,
        String domain,
        @JsonProperty("risk_resolutions") List<AdminAutopilotPolicyRiskResolutionResponse> riskResolutions
) {
}
