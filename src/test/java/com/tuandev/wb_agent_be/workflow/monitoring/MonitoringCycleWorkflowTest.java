package com.tuandev.wb_agent_be.workflow.monitoring;

import com.tuandev.wb_agent_be.config.TemporalWorkflowProperties;
import io.temporal.client.WorkflowFailedException;
import io.temporal.testing.TestWorkflowEnvironment;
import io.temporal.worker.Worker;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;

class MonitoringCycleWorkflowTest {

    private TestWorkflowEnvironment environment;

    @AfterEach
    void tearDown() {
        if (environment != null) {
            environment.close();
        }
    }

    @Test
    void workflowExecutesMonitoringStepInOrder() {
        RecordingActivities activities = new RecordingActivities();
        MonitoringCycleWorkflow workflow = monitoringWorkflow(activities);

        workflow.run("monitoring-cycle-7", new MonitoringCycleWorkflowInput(7L, "scheduled"));

        assertEquals(
                List.of("running:runMonitoringCycle", "execute:7", "completed:markMonitoringCycleComplete"),
                activities.events
        );
    }

    @Test
    void workflowRetriesTransientMonitoringFailure() {
        RecordingActivities activities = new RecordingActivities();
        activities.failAttempts = 1;
        MonitoringCycleWorkflow workflow = monitoringWorkflow(activities);

        workflow.run("monitoring-cycle-7", new MonitoringCycleWorkflowInput(7L, "scheduled"));

        assertEquals(2, activities.attempts);
        assertTrue(activities.events.contains("completed:markMonitoringCycleComplete"));
    }

    @Test
    void workflowMarksFailureForPermanentMonitoringError() {
        RecordingActivities activities = new RecordingActivities();
        activities.permanentFailure = true;
        MonitoringCycleWorkflow workflow = monitoringWorkflow(activities);

        assertThrows(WorkflowFailedException.class,
                () -> workflow.run("monitoring-cycle-7", new MonitoringCycleWorkflowInput(7L, "scheduled")));
        assertTrue(activities.events.stream().anyMatch(event -> event.startsWith("failed:runMonitoringCycle:")));
    }

    private MonitoringCycleWorkflow monitoringWorkflow(RecordingActivities activities) {
        environment = TestWorkflowEnvironment.newInstance();
        Worker worker = environment.newWorker("test-monitoring");
        worker.registerWorkflowImplementationFactory(MonitoringCycleWorkflow.class, () -> {
            TemporalWorkflowProperties properties = new TemporalWorkflowProperties();
            properties.setActivityMaxAttempts(3);
            properties.setMonitoringTaskQueue("test-monitoring");
            return new MonitoringCycleWorkflowImpl(properties);
        });
        worker.registerActivitiesImplementations(activities);
        environment.start();
        return environment.getWorkflowClient().newWorkflowStub(
                MonitoringCycleWorkflow.class,
                io.temporal.client.WorkflowOptions.newBuilder()
                        .setTaskQueue("test-monitoring")
                        .setWorkflowId("monitoring-cycle-7")
                        .build()
        );
    }

    private static final class RecordingActivities implements MonitoringCycleActivities {
        private final List<String> events = new ArrayList<>();
        private int failAttempts;
        private int attempts;
        private boolean permanentFailure;

        @Override
        public void executeMonitoringCycle(Long shopId) {
            attempts++;
            if (permanentFailure) {
                throw io.temporal.failure.ApplicationFailure.newNonRetryableFailure("monitoring broken", "permanent");
            }
            if (failAttempts > 0) {
                failAttempts--;
                throw new RuntimeException("temporary monitoring issue");
            }
            events.add("execute:" + shopId);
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
