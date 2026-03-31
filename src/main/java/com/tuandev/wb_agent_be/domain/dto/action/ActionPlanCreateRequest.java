package com.tuandev.wb_agent_be.domain.dto.action;

import com.tuandev.wb_agent_be.domain.entity.ActionType;

import java.util.Map;

public record ActionPlanCreateRequest(
        ActionType actionType,
        Long targetId,
        Map<String, Object> proposedPayload
) {
}
