package com.tuandev.wb_agent_be.workflow.outcome;

public record DelayedOutcomeReevaluationWorkflowInput(
        Long outcomeId,
        String reason
) {
}
