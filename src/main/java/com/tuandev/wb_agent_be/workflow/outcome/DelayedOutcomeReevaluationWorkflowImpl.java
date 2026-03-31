package com.tuandev.wb_agent_be.workflow.outcome;

import com.tuandev.wb_agent_be.config.TemporalWorkflowProperties;
import io.temporal.activity.ActivityOptions;
import io.temporal.common.RetryOptions;
import io.temporal.workflow.Workflow;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;

public class DelayedOutcomeReevaluationWorkflowImpl implements DelayedOutcomeReevaluationWorkflow {

    private final DelayedOutcomeReevaluationActivities activities;

    public DelayedOutcomeReevaluationWorkflowImpl(TemporalWorkflowProperties properties) {
        this.activities = Workflow.newActivityStub(
                DelayedOutcomeReevaluationActivities.class,
                ActivityOptions.newBuilder()
                        .setStartToCloseTimeout(properties.getActivityStartToCloseTimeout())
                        .setRetryOptions(RetryOptions.newBuilder()
                                .setMaximumAttempts(properties.getActivityMaxAttempts())
                                .setInitialInterval(properties.getActivityInitialRetryInterval())
                                .setMaximumInterval(properties.getActivityMaximumRetryInterval())
                                .build())
                        .build()
        );
    }

    @Override
    public void run(String workflowId, DelayedOutcomeReevaluationWorkflowInput input) {
        String currentStep = "resolveReevaluationDueAt";
        try {
            activities.markRunning(workflowId, currentStep);
            OffsetDateTime dueAt = activities.resolveDueAt(input.outcomeId());
            if (dueAt != null) {
                OffsetDateTime workflowNow = OffsetDateTime.ofInstant(
                        java.time.Instant.ofEpochMilli(Workflow.currentTimeMillis()),
                        ZoneOffset.UTC
                );
                Duration delay = Duration.between(workflowNow, dueAt);
                if (!delay.isNegative() && !delay.isZero()) {
                    currentStep = "waitingForReevaluationWindow";
                    activities.markRunning(workflowId, currentStep);
                    Workflow.sleep(delay);
                }
            }

            currentStep = "reevaluateOutcome";
            activities.markRunning(workflowId, currentStep);
            activities.reevaluateOutcome(input.outcomeId());
            activities.markCompleted(workflowId, "markDelayedOutcomeReevaluationComplete");
        } catch (Exception ex) {
            activities.markFailed(workflowId, currentStep, ex.getMessage());
            throw ex;
        }
    }
}
