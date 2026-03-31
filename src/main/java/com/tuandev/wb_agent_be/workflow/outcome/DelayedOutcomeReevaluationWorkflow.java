package com.tuandev.wb_agent_be.workflow.outcome;

import io.temporal.workflow.WorkflowInterface;
import io.temporal.workflow.WorkflowMethod;

@WorkflowInterface
public interface DelayedOutcomeReevaluationWorkflow {

    @WorkflowMethod
    void run(String workflowId, DelayedOutcomeReevaluationWorkflowInput input);
}
