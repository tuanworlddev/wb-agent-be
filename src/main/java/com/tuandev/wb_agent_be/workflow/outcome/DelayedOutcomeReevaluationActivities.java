package com.tuandev.wb_agent_be.workflow.outcome;

import io.temporal.activity.ActivityInterface;
import io.temporal.activity.ActivityMethod;

import java.time.OffsetDateTime;

@ActivityInterface
public interface DelayedOutcomeReevaluationActivities {

    @ActivityMethod
    OffsetDateTime resolveDueAt(Long outcomeId);

    @ActivityMethod
    void reevaluateOutcome(Long outcomeId);

    @ActivityMethod
    void markRunning(String workflowId, String currentStep);

    @ActivityMethod
    void markCompleted(String workflowId, String currentStep);

    @ActivityMethod
    void markFailed(String workflowId, String currentStep, String reason);
}
