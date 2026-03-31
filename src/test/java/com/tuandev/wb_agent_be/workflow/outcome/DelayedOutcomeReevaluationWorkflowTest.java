package com.tuandev.wb_agent_be.workflow.outcome;

import com.tuandev.wb_agent_be.config.TemporalWorkflowProperties;
import io.temporal.client.WorkflowFailedException;
import io.temporal.testing.TestWorkflowEnvironment;
import io.temporal.worker.Worker;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DelayedOutcomeReevaluationWorkflowTest {

    private TestWorkflowEnvironment environment;

    @AfterEach
    void tearDown() {
        if (environment != null) {
            environment.close();
        }
    }

    @Test
    void workflowWaitsThenReevaluatesInOrder() {
        RecordingActivities activities = new RecordingActivities();
        DelayedOutcomeReevaluationWorkflow workflow = delayedWorkflow(activities);

        workflow.run("delayed-outcome-reevaluation-4", new DelayedOutcomeReevaluationWorkflowInput(4L, "scheduled"));

        assertEquals(
                List.of(
                        "running:resolveReevaluationDueAt",
                        "resolve:4",
                        "running:waitingForReevaluationWindow",
                        "running:reevaluateOutcome",
                        "reevaluate:4",
                        "completed:markDelayedOutcomeReevaluationComplete"
                ),
                activities.events
        );
    }

    @Test
    void workflowRetriesTransientReevaluationFailure() {
        RecordingActivities activities = new RecordingActivities();
        activities.failAttempts = 1;
        DelayedOutcomeReevaluationWorkflow workflow = delayedWorkflow(activities);

        workflow.run("delayed-outcome-reevaluation-5", new DelayedOutcomeReevaluationWorkflowInput(5L, "scheduled"));

        assertEquals(2, activities.attempts);
        assertTrue(activities.events.contains("completed:markDelayedOutcomeReevaluationComplete"));
    }

    @Test
    void workflowMarksFailureForPermanentReevaluationError() {
        RecordingActivities activities = new RecordingActivities();
        activities.permanentFailure = true;
        DelayedOutcomeReevaluationWorkflow workflow = delayedWorkflow(activities);

        assertThrows(WorkflowFailedException.class,
                () -> workflow.run("delayed-outcome-reevaluation-6", new DelayedOutcomeReevaluationWorkflowInput(6L, "scheduled")));
        assertTrue(activities.events.stream().anyMatch(event -> event.startsWith("failed:reevaluateOutcome:")));
    }

    private DelayedOutcomeReevaluationWorkflow delayedWorkflow(RecordingActivities activities) {
        environment = TestWorkflowEnvironment.newInstance();
        Worker worker = environment.newWorker("test-outcome-reevaluation");
        worker.registerWorkflowImplementationFactory(DelayedOutcomeReevaluationWorkflow.class, () -> {
            TemporalWorkflowProperties properties = new TemporalWorkflowProperties();
            properties.setActivityMaxAttempts(3);
            properties.setOutcomeReevaluationTaskQueue("test-outcome-reevaluation");
            return new DelayedOutcomeReevaluationWorkflowImpl(properties);
        });
        worker.registerActivitiesImplementations(activities);
        environment.start();
        return environment.getWorkflowClient().newWorkflowStub(
                DelayedOutcomeReevaluationWorkflow.class,
                io.temporal.client.WorkflowOptions.newBuilder()
                        .setTaskQueue("test-outcome-reevaluation")
                        .setWorkflowId("delayed-outcome-reevaluation-4")
                        .build()
        );
    }

    private static final class RecordingActivities implements DelayedOutcomeReevaluationActivities {
        private final List<String> events = new ArrayList<>();
        private int failAttempts;
        private int attempts;
        private boolean permanentFailure;

        @Override
        public OffsetDateTime resolveDueAt(Long outcomeId) {
            events.add("resolve:" + outcomeId);
            return OffsetDateTime.now().plusSeconds(1);
        }

        @Override
        public void reevaluateOutcome(Long outcomeId) {
            attempts++;
            if (permanentFailure) {
                throw io.temporal.failure.ApplicationFailure.newNonRetryableFailure("reevaluation broken", "permanent");
            }
            if (failAttempts > 0) {
                failAttempts--;
                throw new RuntimeException("temporary reevaluation issue");
            }
            events.add("reevaluate:" + outcomeId);
        }

        @Override
        public void markRunning(String workflowId, String currentStep) {
            events.add("running:" + currentStep);
        }

        @Override
        public void markCompleted(String workflowId, String currentStep) {
            events.add("completed:" + currentStep);
        }

        @Override
        public void markFailed(String workflowId, String currentStep, String reason) {
            events.add("failed:" + currentStep + ":" + reason);
        }
    }
}
