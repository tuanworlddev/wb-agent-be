package com.tuandev.wb_agent_be.workflow.research;

import com.tuandev.wb_agent_be.config.TemporalWorkflowProperties;
import io.temporal.client.WorkflowFailedException;
import io.temporal.testing.TestWorkflowEnvironment;
import io.temporal.worker.Worker;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ResearchSourceRefreshWorkflowTest {

    private TestWorkflowEnvironment environment;

    @AfterEach
    void tearDown() {
        if (environment != null) {
            environment.close();
        }
    }

    @Test
    void workflowExecutesIngestionStepInOrder() {
        RecordingActivities activities = new RecordingActivities();
        ResearchSourceRefreshWorkflow workflow = researchWorkflow(activities);

        workflow.run("research-source-refresh-4", new ResearchSourceRefreshWorkflowInput(4L, "scheduled"));

        assertEquals(
                List.of("running:ingestSource", "ingest:4", "completed:markResearchSourceRefreshComplete"),
                activities.events
        );
    }

    @Test
    void workflowRetriesTransientIngestionFailure() {
        RecordingActivities activities = new RecordingActivities();
        activities.failAttempts = 1;
        ResearchSourceRefreshWorkflow workflow = researchWorkflow(activities);

        workflow.run("research-source-refresh-4", new ResearchSourceRefreshWorkflowInput(4L, "scheduled"));

        assertEquals(2, activities.attempts);
        assertTrue(activities.events.contains("completed:markResearchSourceRefreshComplete"));
    }

    @Test
    void workflowMarksFailureForPermanentIngestionError() {
        RecordingActivities activities = new RecordingActivities();
        activities.permanentFailure = true;
        ResearchSourceRefreshWorkflow workflow = researchWorkflow(activities);

        assertThrows(WorkflowFailedException.class,
                () -> workflow.run("research-source-refresh-4", new ResearchSourceRefreshWorkflowInput(4L, "scheduled")));
        assertTrue(activities.events.stream().anyMatch(event -> event.startsWith("failed:ingestSource:")));
    }

    private ResearchSourceRefreshWorkflow researchWorkflow(RecordingActivities activities) {
        environment = TestWorkflowEnvironment.newInstance();
        Worker worker = environment.newWorker("test-research-refresh");
        worker.registerWorkflowImplementationFactory(ResearchSourceRefreshWorkflow.class, () -> {
            TemporalWorkflowProperties properties = new TemporalWorkflowProperties();
            properties.setActivityMaxAttempts(3);
            properties.setResearchRefreshTaskQueue("test-research-refresh");
            return new ResearchSourceRefreshWorkflowImpl(properties);
        });
        worker.registerActivitiesImplementations(activities);
        environment.start();
        return environment.getWorkflowClient().newWorkflowStub(
                ResearchSourceRefreshWorkflow.class,
                io.temporal.client.WorkflowOptions.newBuilder()
                        .setTaskQueue("test-research-refresh")
                        .setWorkflowId("research-source-refresh-4")
                        .build()
        );
    }

    private static final class RecordingActivities implements ResearchSourceRefreshActivities {
        private final List<String> events = new ArrayList<>();
        private int failAttempts;
        private int attempts;
        private boolean permanentFailure;

        @Override
        public void ingestSource(Long sourceId) {
            attempts++;
            if (permanentFailure) {
                throw io.temporal.failure.ApplicationFailure.newNonRetryableFailure("ingestion broken", "permanent");
            }
            if (failAttempts > 0) {
                failAttempts--;
                throw new RuntimeException("temporary ingestion issue");
            }
            events.add("ingest:" + sourceId);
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
