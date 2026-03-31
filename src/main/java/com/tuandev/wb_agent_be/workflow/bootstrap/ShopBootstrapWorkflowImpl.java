package com.tuandev.wb_agent_be.workflow.bootstrap;

import com.tuandev.wb_agent_be.config.TemporalWorkflowProperties;
import io.temporal.failure.ApplicationFailure;
import io.temporal.workflow.Workflow;

public class ShopBootstrapWorkflowImpl implements ShopBootstrapWorkflow {

    private final ShopBootstrapActivities activities;

    public ShopBootstrapWorkflowImpl(TemporalWorkflowProperties properties) {
        this.activities = Workflow.newActivityStub(
                ShopBootstrapActivities.class,
                io.temporal.activity.ActivityOptions.newBuilder()
                        .setStartToCloseTimeout(properties.getActivityStartToCloseTimeout())
                        .setRetryOptions(io.temporal.common.RetryOptions.newBuilder()
                                .setInitialInterval(properties.getActivityInitialRetryInterval())
                                .setMaximumInterval(properties.getActivityMaximumRetryInterval())
                                .setMaximumAttempts(properties.getActivityMaxAttempts())
                                .build())
                        .build()
        );
    }

    @Override
    public void run(String workflowId, ShopBootstrapWorkflowInput input) {
        String currentStep = "validateShopActive";
        try {
            activities.markRunning(workflowId, currentStep);
            activities.validateShopActive(input.shopId());

            currentStep = "runCardsSyncIfNeeded";
            activities.markRunning(workflowId, currentStep);
            activities.runCardsSyncIfNeeded(input);

            currentStep = "runStocksSyncIfNeeded";
            activities.markRunning(workflowId, currentStep);
            activities.runStocksSyncIfNeeded(input);

            currentStep = "runAnalyticsSyncIfNeeded";
            activities.markRunning(workflowId, currentStep);
            activities.runAnalyticsSyncIfNeeded(input);

            currentStep = "markBootstrapComplete";
            activities.markCompleted(workflowId, currentStep);
        } catch (Exception ex) {
            activities.markFailed(workflowId, currentStep, ex.getMessage());
            if (ex instanceof ApplicationFailure applicationFailure) {
                throw applicationFailure;
            }
            throw ex;
        }
    }
}
