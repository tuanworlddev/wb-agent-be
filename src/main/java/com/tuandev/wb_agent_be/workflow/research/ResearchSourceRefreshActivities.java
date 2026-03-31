package com.tuandev.wb_agent_be.workflow.research;

import io.temporal.activity.ActivityInterface;

@ActivityInterface
public interface ResearchSourceRefreshActivities {

    void ingestSource(Long sourceId);

    void markRunning(String workflowId, String currentStep);

    void markCompleted(String workflowId, String currentStep);

    void markFailed(String workflowId, String currentStep, String reason);
}
