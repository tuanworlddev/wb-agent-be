package com.tuandev.wb_agent_be.service;

import com.tuandev.wb_agent_be.config.SyncProperties;
import com.tuandev.wb_agent_be.config.TemporalWorkflowProperties;
import com.tuandev.wb_agent_be.domain.entity.WbWorkflowInstanceEntity;
import com.tuandev.wb_agent_be.domain.entity.WorkflowBusinessKeyType;
import com.tuandev.wb_agent_be.domain.entity.WorkflowInstanceStatus;
import com.tuandev.wb_agent_be.domain.entity.WorkflowType;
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
import io.temporal.client.WorkflowExecutionAlreadyStarted;
import io.temporal.client.WorkflowOptions;
import io.temporal.client.WorkflowStub;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "workflows.temporal", name = "enabled", havingValue = "true")
public class TemporalDurableWorkflowLauncherService implements DurableWorkflowLauncherService {

    private final WorkflowClient workflowClient;
    private final SyncProperties syncProperties;
    private final TemporalWorkflowProperties temporalWorkflowProperties;
    private final WorkflowInstanceService workflowInstanceService;
    private final TemporalWorkflowStartService temporalWorkflowStartService;

    @Override
    public void launchShopBootstrapWorkflow(Long shopId, Long initiatedByUserId) {
        String workflowId = workflowId(shopId);
        WbWorkflowInstanceEntity existing = workflowInstanceService.findByWorkflowTypeAndShopIdOrNull(WorkflowType.SHOP_BOOTSTRAP, shopId);
        if (existing != null && existing.getStatus() != WorkflowInstanceStatus.FAILED) {
            return;
        }

        workflowInstanceService.recordStarting(
                WorkflowType.SHOP_BOOTSTRAP,
                WorkflowBusinessKeyType.SHOP,
                String.valueOf(shopId),
                workflowId
        );

        ShopBootstrapWorkflow workflow = workflowClient.newWorkflowStub(
                ShopBootstrapWorkflow.class,
                WorkflowOptions.newBuilder()
                        .setTaskQueue(temporalWorkflowProperties.getBootstrapTaskQueue())
                        .setWorkflowId(workflowId)
                        .setWorkflowRunTimeout(temporalWorkflowProperties.getWorkflowRunTimeout())
                        .build()
        );

        ShopBootstrapWorkflowInput input = new ShopBootstrapWorkflowInput(
                shopId,
                syncProperties.getCards().getDefaultLimit(),
                syncProperties.getCards().isDefaultOnePage(),
                syncProperties.getStocks().getDefaultSizeLimit(),
                syncProperties.getStocks().getDefaultWarehouseLimit(),
                syncProperties.getAnalytics().getDefaultLimit(),
                syncProperties.getAnalytics().getDefaultPeriodDays(),
                syncProperties.getAnalytics().isDefaultOnePage(),
                initiatedByUserId
        );

        try {
            WorkflowExecution execution = temporalWorkflowStartService.startShopBootstrapWorkflow(workflow, workflowId, input);
            workflowInstanceService.attachRunId(workflowId, execution.getRunId());
        } catch (WorkflowExecutionAlreadyStarted ignored) {
            WorkflowStub stub = WorkflowStub.fromTyped(workflow);
            workflowInstanceService.attachRunId(workflowId, stub.getExecution().getRunId());
        } catch (Exception ex) {
            workflowInstanceService.markFailed(workflowId, "starting", ex.getMessage());
            throw ex;
        }
    }

    @Override
    public boolean launchMonitoringCycleWorkflow(Long shopId, String reason) {
        WbWorkflowInstanceEntity existing = workflowInstanceService.findByWorkflowTypeAndBusinessKeyOrNull(
                WorkflowType.MONITORING_CYCLE,
                WorkflowBusinessKeyType.SHOP,
                String.valueOf(shopId)
        );
        if (existing != null && (existing.getStatus() == WorkflowInstanceStatus.STARTING || existing.getStatus() == WorkflowInstanceStatus.RUNNING)) {
            return false;
        }

        String workflowId = "monitoring-cycle-" + shopId + "-" + System.currentTimeMillis();
        workflowInstanceService.recordStarting(
                WorkflowType.MONITORING_CYCLE,
                WorkflowBusinessKeyType.SHOP,
                String.valueOf(shopId),
                workflowId
        );

        MonitoringCycleWorkflow workflow = workflowClient.newWorkflowStub(
                MonitoringCycleWorkflow.class,
                WorkflowOptions.newBuilder()
                        .setTaskQueue(temporalWorkflowProperties.getMonitoringTaskQueue())
                        .setWorkflowId(workflowId)
                        .setWorkflowRunTimeout(temporalWorkflowProperties.getWorkflowRunTimeout())
                        .build()
        );

        try {
            WorkflowExecution execution = temporalWorkflowStartService.startMonitoringCycleWorkflow(
                    workflow,
                    workflowId,
                    new MonitoringCycleWorkflowInput(shopId, reason)
            );
            workflowInstanceService.attachRunId(workflowId, execution.getRunId());
            return true;
        } catch (WorkflowExecutionAlreadyStarted ignored) {
            WorkflowStub stub = WorkflowStub.fromTyped(workflow);
            workflowInstanceService.attachRunId(workflowId, stub.getExecution().getRunId());
            return false;
        } catch (Exception ex) {
            workflowInstanceService.markFailed(workflowId, "starting", ex.getMessage());
            throw ex;
        }
    }

    @Override
    public boolean launchResearchSourceRefreshWorkflow(Long sourceId, String reason) {
        WbWorkflowInstanceEntity existing = workflowInstanceService.findByWorkflowTypeAndBusinessKeyOrNull(
                WorkflowType.RESEARCH_SOURCE_REFRESH,
                WorkflowBusinessKeyType.RESEARCH_SOURCE,
                String.valueOf(sourceId)
        );
        if (existing != null && (existing.getStatus() == WorkflowInstanceStatus.STARTING || existing.getStatus() == WorkflowInstanceStatus.RUNNING)) {
            return false;
        }

        String workflowId = "research-source-refresh-" + sourceId + "-" + System.currentTimeMillis();
        workflowInstanceService.recordStarting(
                WorkflowType.RESEARCH_SOURCE_REFRESH,
                WorkflowBusinessKeyType.RESEARCH_SOURCE,
                String.valueOf(sourceId),
                workflowId
        );

        ResearchSourceRefreshWorkflow workflow = workflowClient.newWorkflowStub(
                ResearchSourceRefreshWorkflow.class,
                WorkflowOptions.newBuilder()
                        .setTaskQueue(temporalWorkflowProperties.getResearchRefreshTaskQueue())
                        .setWorkflowId(workflowId)
                        .setWorkflowRunTimeout(temporalWorkflowProperties.getWorkflowRunTimeout())
                        .build()
        );

        try {
            WorkflowExecution execution = temporalWorkflowStartService.startResearchSourceRefreshWorkflow(
                    workflow,
                    workflowId,
                    new ResearchSourceRefreshWorkflowInput(sourceId, reason)
            );
            workflowInstanceService.attachRunId(workflowId, execution.getRunId());
            return true;
        } catch (WorkflowExecutionAlreadyStarted ignored) {
            WorkflowStub stub = WorkflowStub.fromTyped(workflow);
            workflowInstanceService.attachRunId(workflowId, stub.getExecution().getRunId());
            return false;
        } catch (Exception ex) {
            workflowInstanceService.markFailed(workflowId, "starting", ex.getMessage());
            throw ex;
        }
    }

    @Override
    public boolean launchDelayedOutcomeReevaluationWorkflow(Long outcomeId, String reason) {
        WbWorkflowInstanceEntity existing = workflowInstanceService.findByWorkflowTypeAndBusinessKeyOrNull(
                WorkflowType.DELAYED_OUTCOME_REEVALUATION,
                WorkflowBusinessKeyType.ACTION_OUTCOME,
                String.valueOf(outcomeId)
        );
        if (existing != null && (existing.getStatus() == WorkflowInstanceStatus.STARTING || existing.getStatus() == WorkflowInstanceStatus.RUNNING)) {
            return false;
        }

        String workflowId = "delayed-outcome-reevaluation-" + outcomeId;
        workflowInstanceService.recordStarting(
                WorkflowType.DELAYED_OUTCOME_REEVALUATION,
                WorkflowBusinessKeyType.ACTION_OUTCOME,
                String.valueOf(outcomeId),
                workflowId
        );

        DelayedOutcomeReevaluationWorkflow workflow = workflowClient.newWorkflowStub(
                DelayedOutcomeReevaluationWorkflow.class,
                WorkflowOptions.newBuilder()
                        .setTaskQueue(temporalWorkflowProperties.getOutcomeReevaluationTaskQueue())
                        .setWorkflowId(workflowId)
                        .setWorkflowRunTimeout(temporalWorkflowProperties.getWorkflowRunTimeout())
                        .build()
        );

        try {
            WorkflowExecution execution = temporalWorkflowStartService.startDelayedOutcomeReevaluationWorkflow(
                    workflow,
                    workflowId,
                    new DelayedOutcomeReevaluationWorkflowInput(outcomeId, reason)
            );
            workflowInstanceService.attachRunId(workflowId, execution.getRunId());
            return true;
        } catch (WorkflowExecutionAlreadyStarted ignored) {
            WorkflowStub stub = WorkflowStub.fromTyped(workflow);
            workflowInstanceService.attachRunId(workflowId, stub.getExecution().getRunId());
            return false;
        } catch (Exception ex) {
            workflowInstanceService.markFailed(workflowId, "starting", ex.getMessage());
            throw ex;
        }
    }

    private String workflowId(Long shopId) {
        return "shop-bootstrap-" + shopId;
    }
}
