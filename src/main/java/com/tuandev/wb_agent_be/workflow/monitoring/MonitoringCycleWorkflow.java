package com.tuandev.wb_agent_be.workflow.monitoring;

import io.temporal.workflow.WorkflowInterface;
import io.temporal.workflow.WorkflowMethod;

@WorkflowInterface
public interface MonitoringCycleWorkflow {

    @WorkflowMethod
    void run(String workflowId, MonitoringCycleWorkflowInput input);
}
