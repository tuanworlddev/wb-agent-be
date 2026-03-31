package com.tuandev.wb_agent_be.domain.dto.admin;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.tuandev.wb_agent_be.domain.entity.ActionType;

import java.util.List;

public record AdminAutopilotPolicyStateResponse(
        @JsonProperty("policy_items") List<AdminControlPlaneItemResponse> policyItems,
        @JsonProperty("hard_auto_execution_ceiling") List<ActionType> hardAutoExecutionCeiling,
        @JsonProperty("executable_action_types") List<ActionType> executableActionTypes,
        @JsonProperty("action_resolutions") List<AdminAutopilotPolicyActionResponse> actionResolutions,
        @JsonProperty("refreshed_at") String refreshedAt
) {
}
