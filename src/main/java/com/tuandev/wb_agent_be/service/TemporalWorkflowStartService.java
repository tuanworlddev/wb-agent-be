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

public interface TemporalWorkflowStartService {

    WorkflowExecution startShopBootstrapWorkflow(ShopBootstrapWorkflow workflow,
                                                 String workflowId,
                                                 ShopBootstrapWorkflowInput input);

    WorkflowExecution startMonitoringCycleWorkflow(MonitoringCycleWorkflow workflow,
                                                   String workflowId,
                                                   MonitoringCycleWorkflowInput input);

    WorkflowExecution startResearchSourceRefreshWorkflow(ResearchSourceRefreshWorkflow workflow,
                                                         String workflowId,
                                                         ResearchSourceRefreshWorkflowInput input);

    WorkflowExecution startDelayedOutcomeReevaluationWorkflow(DelayedOutcomeReevaluationWorkflow workflow,
                                                              String workflowId,
                                                              DelayedOutcomeReevaluationWorkflowInput input);
}
