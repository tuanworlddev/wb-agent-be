package com.tuandev.wb_agent_be.workflow.monitoring;

import com.tuandev.wb_agent_be.config.TemporalWorkflowProperties;
import io.temporal.common.RetryOptions;
import io.temporal.workflow.Workflow;

public class MonitoringCycleWorkflowImpl implements MonitoringCycleWorkflow {

    private final MonitoringCycleActivities activities;

    public MonitoringCycleWorkflowImpl(TemporalWorkflowProperties properties) {
        this.activities = Workflow.newActivityStub(
                MonitoringCycleActivities.class,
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
    public void run(String workflowId, MonitoringCycleWorkflowInput input) {
        String currentStep = "runMonitoringCycle";
        try {
            activities.markRunning(workflowId, currentStep);
            activities.executeMonitoringCycle(input.shopId());
            activities.markCompleted(workflowId, "markMonitoringCycleComplete");
        } catch (Exception ex) {
            activities.markFailed(workflowId, currentStep, ex.getMessage());
            throw ex;
        }
    }
}
