package com.tuandev.wb_agent_be.workflow.bootstrap;

import com.tuandev.wb_agent_be.config.TemporalWorkflowProperties;
import io.temporal.client.WorkflowClient;
import io.temporal.testing.TestWorkflowEnvironment;
import io.temporal.worker.Worker;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ShopBootstrapWorkflowTest {

    private TestWorkflowEnvironment environment;

    @AfterEach
    void tearDown() {
        if (environment != null) {
            environment.close();
        }
    }

    @Test
    void workflowRunsStepsInOrder() {
        RecordingActivities activities = new RecordingActivities();
        ShopBootstrapWorkflow workflow = bootstrapWorkflow(activities);

        workflow.run("shop-bootstrap-1", input());

        assertEquals(
                List.of(
                        "running:validateShopActive",
                        "validate",
                        "running:runCardsSyncIfNeeded",
                        "cards:COMPLETED",
                        "running:runStocksSyncIfNeeded",
                        "stocks:COMPLETED",
                        "running:runAnalyticsSyncIfNeeded",
                        "analytics:COMPLETED",
                        "completed:markBootstrapComplete"
                ),
                activities.events
        );
    }

    @Test
    void workflowRetriesTransientFailureAndContinues() {
        RecordingActivities activities = new RecordingActivities();
        activities.failCardsAttempts = 1;
        ShopBootstrapWorkflow workflow = bootstrapWorkflow(activities);

        workflow.run("shop-bootstrap-1", input());

        assertEquals(2, activities.cardsAttempts);
        assertTrue(activities.events.contains("cards:COMPLETED"));
        assertTrue(activities.events.contains("completed:markBootstrapComplete"));
    }

    @Test
    void workflowMarksFailureForPermanentError() {
        RecordingActivities activities = new RecordingActivities();
        activities.failAnalyticsPermanently = true;
        ShopBootstrapWorkflow workflow = bootstrapWorkflow(activities);

        assertThrows(io.temporal.client.WorkflowFailedException.class, () -> workflow.run("shop-bootstrap-1", input()));

        assertTrue(activities.events.stream().anyMatch(event -> event.startsWith("failed:runAnalyticsSyncIfNeeded:")));
    }

    private ShopBootstrapWorkflow bootstrapWorkflow(RecordingActivities activities) {
        environment = TestWorkflowEnvironment.newInstance();
        Worker worker = environment.newWorker("test-bootstrap");
        worker.registerWorkflowImplementationFactory(ShopBootstrapWorkflow.class, () -> {
            TemporalWorkflowProperties properties = new TemporalWorkflowProperties();
            properties.setActivityMaxAttempts(3);
            properties.setBootstrapTaskQueue("test-bootstrap");
            return new ShopBootstrapWorkflowImpl(properties);
        });
        worker.registerActivitiesImplementations(activities);
        environment.start();
        return environment.getWorkflowClient().newWorkflowStub(
                ShopBootstrapWorkflow.class,
                io.temporal.client.WorkflowOptions.newBuilder()
                        .setTaskQueue("test-bootstrap")
                        .setWorkflowId("shop-bootstrap-1")
                        .build()
        );
    }

    private ShopBootstrapWorkflowInput input() {
        return new ShopBootstrapWorkflowInput(1L, 10, true, 5, 1, 5, 30, true, 99L);
    }

    private static final class RecordingActivities implements ShopBootstrapActivities {
        private final List<String> events = new ArrayList<>();
        private int failCardsAttempts;
        private int cardsAttempts;
        private boolean failAnalyticsPermanently;

        @Override
        public void validateShopActive(Long shopId) {
            events.add("validate");
        }

        @Override
        public WorkflowStepResult runCardsSyncIfNeeded(ShopBootstrapWorkflowInput input) {
            cardsAttempts++;
            if (failCardsAttempts > 0) {
                failCardsAttempts--;
                throw new RuntimeException("temporary cards issue");
            }
            events.add("cards:COMPLETED");
            return new WorkflowStepResult("cards", "COMPLETED");
        }

        @Override
        public WorkflowStepResult runStocksSyncIfNeeded(ShopBootstrapWorkflowInput input) {
            events.add("stocks:COMPLETED");
            return new WorkflowStepResult("stocks", "COMPLETED");
        }

        @Override
        public WorkflowStepResult runAnalyticsSyncIfNeeded(ShopBootstrapWorkflowInput input) {
            if (failAnalyticsPermanently) {
                throw io.temporal.failure.ApplicationFailure.newNonRetryableFailure("analytics broken", "permanent");
            }
            events.add("analytics:COMPLETED");
            return new WorkflowStepResult("analytics", "COMPLETED");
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
