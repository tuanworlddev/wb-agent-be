package com.tuandev.wb_agent_be.workflow.bootstrap;

import io.temporal.workflow.WorkflowInterface;
import io.temporal.workflow.WorkflowMethod;

@WorkflowInterface
public interface ShopBootstrapWorkflow {

    @WorkflowMethod
    void run(String workflowId, ShopBootstrapWorkflowInput input);
}
