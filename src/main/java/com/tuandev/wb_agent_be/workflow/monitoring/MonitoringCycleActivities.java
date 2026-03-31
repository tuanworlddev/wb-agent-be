package com.tuandev.wb_agent_be.workflow.monitoring;

import io.temporal.activity.ActivityInterface;

@ActivityInterface
public interface MonitoringCycleActivities {

    void executeMonitoringCycle(Long shopId);

    void markRunning(String workflowId, String currentStep);

    void markCompleted(String workflowId, String currentStep);

    void markFailed(String workflowId, String currentStep, String reason);
}
