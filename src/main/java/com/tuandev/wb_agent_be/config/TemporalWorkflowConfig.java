package com.tuandev.wb_agent_be.config;

import com.tuandev.wb_agent_be.workflow.bootstrap.ShopBootstrapActivities;
import com.tuandev.wb_agent_be.workflow.bootstrap.ShopBootstrapWorkflowImpl;
import com.tuandev.wb_agent_be.workflow.monitoring.MonitoringCycleActivities;
import com.tuandev.wb_agent_be.workflow.monitoring.MonitoringCycleWorkflow;
import com.tuandev.wb_agent_be.workflow.monitoring.MonitoringCycleWorkflowImpl;
import com.tuandev.wb_agent_be.workflow.outcome.DelayedOutcomeReevaluationActivities;
import com.tuandev.wb_agent_be.workflow.outcome.DelayedOutcomeReevaluationWorkflow;
import com.tuandev.wb_agent_be.workflow.outcome.DelayedOutcomeReevaluationWorkflowImpl;
import com.tuandev.wb_agent_be.workflow.research.ResearchSourceRefreshActivities;
import com.tuandev.wb_agent_be.workflow.research.ResearchSourceRefreshWorkflow;
import com.tuandev.wb_agent_be.workflow.research.ResearchSourceRefreshWorkflowImpl;
import io.temporal.client.WorkflowClient;
import io.temporal.serviceclient.WorkflowServiceStubs;
import io.temporal.serviceclient.WorkflowServiceStubsOptions;
import io.temporal.worker.Worker;
import io.temporal.worker.WorkerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.SmartLifecycle;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@ConditionalOnProperty(prefix = "workflows.temporal", name = "enabled", havingValue = "true")
public class TemporalWorkflowConfig {

    @Bean
    WorkflowServiceStubs workflowServiceStubs(TemporalWorkflowProperties properties) {
        return WorkflowServiceStubs.newServiceStubs(
                WorkflowServiceStubsOptions.newBuilder()
                        .setTarget(properties.getTarget())
                        .build()
        );
    }

    @Bean
    WorkflowClient workflowClient(WorkflowServiceStubs serviceStubs, TemporalWorkflowProperties properties) {
        return WorkflowClient.newInstance(
                serviceStubs,
                io.temporal.client.WorkflowClientOptions.newBuilder()
                        .setNamespace(properties.getNamespace())
                        .build()
        );
    }

    @Bean
    WorkerFactory workerFactory(WorkflowClient workflowClient) {
        return WorkerFactory.newInstance(workflowClient);
    }

    @Bean
    SmartLifecycle temporalBootstrapWorkerLifecycle(WorkerFactory workerFactory,
                                                    TemporalWorkflowProperties properties,
                                                    ShopBootstrapActivities shopBootstrapActivities,
                                                    MonitoringCycleActivities monitoringCycleActivities,
                                                    ResearchSourceRefreshActivities researchSourceRefreshActivities,
                                                    DelayedOutcomeReevaluationActivities delayedOutcomeReevaluationActivities) {
        return new SmartLifecycle() {
            private volatile boolean running;

            @Override
            public void start() {
                if (running || !properties.isWorkerAutoStart()) {
                    return;
                }
                Worker bootstrapWorker = workerFactory.newWorker(properties.getBootstrapTaskQueue());
                bootstrapWorker.registerWorkflowImplementationFactory(
                        com.tuandev.wb_agent_be.workflow.bootstrap.ShopBootstrapWorkflow.class,
                        () -> new ShopBootstrapWorkflowImpl(properties)
                );
                bootstrapWorker.registerActivitiesImplementations(shopBootstrapActivities);

                Worker monitoringWorker = workerFactory.newWorker(properties.getMonitoringTaskQueue());
                monitoringWorker.registerWorkflowImplementationFactory(
                        MonitoringCycleWorkflow.class,
                        () -> new MonitoringCycleWorkflowImpl(properties)
                );
                monitoringWorker.registerActivitiesImplementations(monitoringCycleActivities);

                Worker researchWorker = workerFactory.newWorker(properties.getResearchRefreshTaskQueue());
                researchWorker.registerWorkflowImplementationFactory(
                        ResearchSourceRefreshWorkflow.class,
                        () -> new ResearchSourceRefreshWorkflowImpl(properties)
                );
                researchWorker.registerActivitiesImplementations(researchSourceRefreshActivities);

                Worker outcomeWorker = workerFactory.newWorker(properties.getOutcomeReevaluationTaskQueue());
                outcomeWorker.registerWorkflowImplementationFactory(
                        DelayedOutcomeReevaluationWorkflow.class,
                        () -> new DelayedOutcomeReevaluationWorkflowImpl(properties)
                );
                outcomeWorker.registerActivitiesImplementations(delayedOutcomeReevaluationActivities);
                workerFactory.start();
                running = true;
            }

            @Override
            public void stop() {
                if (!running) {
                    return;
                }
                workerFactory.shutdown();
                running = false;
            }

            @Override
            public boolean isRunning() {
                return running;
            }
        };
    }
}
