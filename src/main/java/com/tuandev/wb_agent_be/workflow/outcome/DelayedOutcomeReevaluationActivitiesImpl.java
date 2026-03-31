package com.tuandev.wb_agent_be.workflow.outcome;

import com.tuandev.wb_agent_be.service.ActionOutcomeService;
import com.tuandev.wb_agent_be.service.WorkflowInstanceService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.OffsetDateTime;

@Component
@RequiredArgsConstructor
public class DelayedOutcomeReevaluationActivitiesImpl implements DelayedOutcomeReevaluationActivities {

    private final ActionOutcomeService actionOutcomeService;
    private final WorkflowInstanceService workflowInstanceService;

    @Override
    public OffsetDateTime resolveDueAt(Long outcomeId) {
        return actionOutcomeService.resolveReevaluationDueAt(outcomeId);
    }

    @Override
    public void reevaluateOutcome(Long outcomeId) {
        actionOutcomeService.runDelayedReevaluation(outcomeId);
    }

    @Override
    public void markRunning(String workflowId, String currentStep) {
        workflowInstanceService.markRunning(workflowId, currentStep);
    }

    @Override
    public void markCompleted(String workflowId, String currentStep) {
        workflowInstanceService.markCompleted(workflowId, currentStep);
    }

    @Override
    public void markFailed(String workflowId, String currentStep, String reason) {
        workflowInstanceService.markFailed(workflowId, currentStep, reason);
    }
}
