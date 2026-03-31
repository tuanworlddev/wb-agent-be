package com.tuandev.wb_agent_be.workflow.research;

public record ResearchSourceRefreshWorkflowInput(
        Long sourceId,
        String reason
) {
}
