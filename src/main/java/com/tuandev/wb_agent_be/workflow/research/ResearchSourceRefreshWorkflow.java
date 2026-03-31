package com.tuandev.wb_agent_be.workflow.research;

import io.temporal.workflow.WorkflowInterface;
import io.temporal.workflow.WorkflowMethod;

@WorkflowInterface
public interface ResearchSourceRefreshWorkflow {

    @WorkflowMethod
    void run(String workflowId, ResearchSourceRefreshWorkflowInput input);
}
