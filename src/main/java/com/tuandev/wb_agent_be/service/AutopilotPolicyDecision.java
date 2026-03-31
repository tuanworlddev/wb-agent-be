package com.tuandev.wb_agent_be.service;

import com.tuandev.wb_agent_be.domain.entity.ActionExecutionMode;
import com.tuandev.wb_agent_be.domain.entity.AutopilotPolicyDomain;
import com.tuandev.wb_agent_be.domain.entity.AutopilotPolicySource;
import com.tuandev.wb_agent_be.domain.entity.AutopilotTier;

import java.util.LinkedHashMap;
import java.util.Map;

public record AutopilotPolicyDecision(
        AutopilotTier tier,
        ActionExecutionMode executionMode,
        AutopilotPolicyDomain domain,
        AutopilotPolicySource source,
        String reason,
        boolean domainEnabled,
        boolean withinAutoExecutionCeiling
) {

    public Map<String, Object> toPolicyDetails() {
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("autopilotTier", tier.name());
        details.put("executionMode", executionMode.name());
        details.put("policySource", source.name());
        details.put("policyReason", reason);
        details.put("policyDomain", domain.name());
        details.put("domainEnabled", domainEnabled);
        details.put("withinAutoExecutionCeiling", withinAutoExecutionCeiling);
        return details;
    }
}
