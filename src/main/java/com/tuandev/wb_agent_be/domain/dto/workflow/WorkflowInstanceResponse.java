package com.tuandev.wb_agent_be.domain.dto.workflow;

import com.tuandev.wb_agent_be.domain.entity.WorkflowInstanceStatus;
import com.tuandev.wb_agent_be.domain.entity.WorkflowType;

public record WorkflowInstanceResponse(
        WorkflowType workflowType,
        String workflowId,
        String runId,
        WorkflowInstanceStatus status,
        String currentStep,
        String startedAt,
        String updatedAt,
        String completedAt,
        String lastError
) {
}
