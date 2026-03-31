package com.tuandev.wb_agent_be.workflow.research;

import com.tuandev.wb_agent_be.config.TemporalWorkflowProperties;
import io.temporal.common.RetryOptions;
import io.temporal.workflow.Workflow;

public class ResearchSourceRefreshWorkflowImpl implements ResearchSourceRefreshWorkflow {

    private final ResearchSourceRefreshActivities activities;

    public ResearchSourceRefreshWorkflowImpl(TemporalWorkflowProperties properties) {
        this.activities = Workflow.newActivityStub(
                ResearchSourceRefreshActivities.class,
                io.temporal.activity.ActivityOptions.newBuilder()
                        .setStartToCloseTimeout(properties.getActivityStartToCloseTimeout())
                        .setRetryOptions(RetryOptions.newBuilder()
                                .setInitialInterval(properties.getActivityInitialRetryInterval())
                                .setMaximumInterval(properties.getActivityMaximumRetryInterval())
                                .setMaximumAttempts(properties.getActivityMaxAttempts())
                                .build())
                        .build()
        );
    }

    @Override
    public void run(String workflowId, ResearchSourceRefreshWorkflowInput input) {
        String currentStep = "ingestSource";
        try {
            activities.markRunning(workflowId, currentStep);
            activities.ingestSource(input.sourceId());
            activities.markCompleted(workflowId, "markResearchSourceRefreshComplete");
        } catch (Exception ex) {
            activities.markFailed(workflowId, currentStep, ex.getMessage());
            throw ex;
        }
    }
}
