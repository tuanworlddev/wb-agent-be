package com.tuandev.wb_agent_be.workflow.bootstrap;

import io.temporal.activity.ActivityInterface;
import io.temporal.activity.ActivityMethod;

@ActivityInterface
public interface ShopBootstrapActivities {

    @ActivityMethod
    void validateShopActive(Long shopId);

    @ActivityMethod
    WorkflowStepResult runCardsSyncIfNeeded(ShopBootstrapWorkflowInput input);

    @ActivityMethod
    WorkflowStepResult runStocksSyncIfNeeded(ShopBootstrapWorkflowInput input);

    @ActivityMethod
    WorkflowStepResult runAnalyticsSyncIfNeeded(ShopBootstrapWorkflowInput input);

    @ActivityMethod
    void markRunning(String workflowId, String currentStep);

    @ActivityMethod
    void markCompleted(String workflowId, String currentStep);

    @ActivityMethod
    void markFailed(String workflowId, String currentStep, String reason);
}
