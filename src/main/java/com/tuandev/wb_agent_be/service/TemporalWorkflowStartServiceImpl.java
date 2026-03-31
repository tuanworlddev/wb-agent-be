package com.tuandev.wb_agent_be.service;

import com.tuandev.wb_agent_be.workflow.bootstrap.ShopBootstrapWorkflow;
import com.tuandev.wb_agent_be.workflow.bootstrap.ShopBootstrapWorkflowInput;
import com.tuandev.wb_agent_be.workflow.monitoring.MonitoringCycleWorkflow;
import com.tuandev.wb_agent_be.workflow.monitoring.MonitoringCycleWorkflowInput;
import com.tuandev.wb_agent_be.workflow.outcome.DelayedOutcomeReevaluationWorkflow;
import com.tuandev.wb_agent_be.workflow.outcome.DelayedOutcomeReevaluationWorkflowInput;
import com.tuandev.wb_agent_be.workflow.research.ResearchSourceRefreshWorkflow;
import com.tuandev.wb_agent_be.workflow.research.ResearchSourceRefreshWorkflowInput;
import io.temporal.api.common.v1.WorkflowExecution;
import io.temporal.client.WorkflowClient;
import org.springframework.stereotype.Service;

@Service
public class TemporalWorkflowStartServiceImpl implements TemporalWorkflowStartService {

    @Override
    public WorkflowExecution startShopBootstrapWorkflow(ShopBootstrapWorkflow workflow,
                                                        String workflowId,
                                                        ShopBootstrapWorkflowInput input) {
        return WorkflowClient.start(workflow::run, workflowId, input);
    }

    @Override
    public WorkflowExecution startMonitoringCycleWorkflow(MonitoringCycleWorkflow workflow,
                                                          String workflowId,
                                                          MonitoringCycleWorkflowInput input) {
        return WorkflowClient.start(workflow::run, workflowId, input);
    }

    @Override
    public WorkflowExecution startResearchSourceRefreshWorkflow(ResearchSourceRefreshWorkflow workflow,
                                                                String workflowId,
                                                                ResearchSourceRefreshWorkflowInput input) {
        return WorkflowClient.start(workflow::run, workflowId, input);
    }

    @Override
    public WorkflowExecution startDelayedOutcomeReevaluationWorkflow(DelayedOutcomeReevaluationWorkflow workflow,
                                                                     String workflowId,
                                                                     DelayedOutcomeReevaluationWorkflowInput input) {
        return WorkflowClient.start(workflow::run, workflowId, input);
    }
}
