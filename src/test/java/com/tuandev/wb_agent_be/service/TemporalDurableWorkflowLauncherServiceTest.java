package com.tuandev.wb_agent_be.service;

import com.tuandev.wb_agent_be.config.SyncProperties;
import com.tuandev.wb_agent_be.config.TemporalWorkflowProperties;
import com.tuandev.wb_agent_be.domain.entity.WbWorkflowInstanceEntity;
import com.tuandev.wb_agent_be.domain.entity.WorkflowBusinessKeyType;
import com.tuandev.wb_agent_be.domain.entity.WorkflowInstanceStatus;
import com.tuandev.wb_agent_be.domain.entity.WorkflowType;
import com.tuandev.wb_agent_be.workflow.bootstrap.ShopBootstrapWorkflow;
import com.tuandev.wb_agent_be.workflow.monitoring.MonitoringCycleWorkflow;
import com.tuandev.wb_agent_be.workflow.outcome.DelayedOutcomeReevaluationWorkflow;
import com.tuandev.wb_agent_be.workflow.research.ResearchSourceRefreshWorkflow;
import io.temporal.api.common.v1.WorkflowExecution;
import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowOptions;
import org.junit.jupiter.api.Test;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class TemporalDurableWorkflowLauncherServiceTest {

    @Test
    void launchUsesDeterministicWorkflowIdAndStoresRunId() {
        WorkflowClient workflowClient = mock(WorkflowClient.class);
        ShopBootstrapWorkflow workflow = mock(ShopBootstrapWorkflow.class);
        SyncProperties syncProperties = new SyncProperties();
        TemporalWorkflowProperties temporalProperties = new TemporalWorkflowProperties();
        WorkflowInstanceService workflowInstanceService = mock(WorkflowInstanceService.class);
        TemporalWorkflowStartService temporalWorkflowStartService = mock(TemporalWorkflowStartService.class);

        when(workflowClient.newWorkflowStub(eq(ShopBootstrapWorkflow.class), any(WorkflowOptions.class))).thenReturn(workflow);
        when(temporalWorkflowStartService.startShopBootstrapWorkflow(eq(workflow), eq("shop-bootstrap-7"), any()))
                .thenReturn(WorkflowExecution.newBuilder().setWorkflowId("shop-bootstrap-7").setRunId("run-123").build());

        TemporalDurableWorkflowLauncherService service = new TemporalDurableWorkflowLauncherService(
                workflowClient,
                syncProperties,
                temporalProperties,
                workflowInstanceService,
                temporalWorkflowStartService
        );

        service.launchShopBootstrapWorkflow(7L, 99L);

        verify(workflowInstanceService).recordStarting(any(), any(), eq("7"), eq("shop-bootstrap-7"));
        verify(workflowInstanceService).attachRunId("shop-bootstrap-7", "run-123");
    }

    @Test
    void launchSkipsWhenExistingWorkflowIsActive() {
        WorkflowClient workflowClient = mock(WorkflowClient.class);
        SyncProperties syncProperties = new SyncProperties();
        TemporalWorkflowProperties temporalProperties = new TemporalWorkflowProperties();
        WorkflowInstanceService workflowInstanceService = mock(WorkflowInstanceService.class);
        TemporalWorkflowStartService temporalWorkflowStartService = mock(TemporalWorkflowStartService.class);
        WbWorkflowInstanceEntity existing = new WbWorkflowInstanceEntity();
        existing.setStatus(WorkflowInstanceStatus.RUNNING);

        when(workflowInstanceService.findByWorkflowTypeAndShopIdOrNull(WorkflowType.SHOP_BOOTSTRAP, 7L)).thenReturn(existing);

        TemporalDurableWorkflowLauncherService service = new TemporalDurableWorkflowLauncherService(
                workflowClient,
                syncProperties,
                temporalProperties,
                workflowInstanceService,
                temporalWorkflowStartService
        );

        service.launchShopBootstrapWorkflow(7L, 99L);

        verifyNoInteractions(workflowClient);
        verify(workflowInstanceService, never()).recordStarting(any(), any(), anyString(), anyString());
    }

    @Test
    void launchMarksFailedWhenStartThrows() {
        WorkflowClient workflowClient = mock(WorkflowClient.class);
        ShopBootstrapWorkflow workflow = mock(ShopBootstrapWorkflow.class);
        SyncProperties syncProperties = new SyncProperties();
        TemporalWorkflowProperties temporalProperties = new TemporalWorkflowProperties();
        WorkflowInstanceService workflowInstanceService = mock(WorkflowInstanceService.class);
        TemporalWorkflowStartService temporalWorkflowStartService = mock(TemporalWorkflowStartService.class);

        when(workflowClient.newWorkflowStub(eq(ShopBootstrapWorkflow.class), any(WorkflowOptions.class))).thenReturn(workflow);
        when(temporalWorkflowStartService.startShopBootstrapWorkflow(eq(workflow), eq("shop-bootstrap-7"), any()))
                .thenThrow(new RuntimeException("temporal down"));

        TemporalDurableWorkflowLauncherService service = new TemporalDurableWorkflowLauncherService(
                workflowClient,
                syncProperties,
                temporalProperties,
                workflowInstanceService,
                temporalWorkflowStartService
        );

        org.junit.jupiter.api.Assertions.assertThrows(RuntimeException.class, () -> service.launchShopBootstrapWorkflow(7L, 99L));

        verify(workflowInstanceService).markFailed("shop-bootstrap-7", "starting", "temporal down");
    }

    @Test
    void launchMonitoringWorkflowUsesLatestBusinessKeyAndStoresRunId() {
        WorkflowClient workflowClient = mock(WorkflowClient.class);
        MonitoringCycleWorkflow workflow = mock(MonitoringCycleWorkflow.class);
        SyncProperties syncProperties = new SyncProperties();
        TemporalWorkflowProperties temporalProperties = new TemporalWorkflowProperties();
        WorkflowInstanceService workflowInstanceService = mock(WorkflowInstanceService.class);
        TemporalWorkflowStartService temporalWorkflowStartService = mock(TemporalWorkflowStartService.class);

        when(workflowClient.newWorkflowStub(eq(MonitoringCycleWorkflow.class), any(WorkflowOptions.class))).thenReturn(workflow);
        when(temporalWorkflowStartService.startMonitoringCycleWorkflow(eq(workflow), anyString(), any()))
                .thenReturn(WorkflowExecution.newBuilder().setRunId("monitor-run").build());

        TemporalDurableWorkflowLauncherService service = new TemporalDurableWorkflowLauncherService(
                workflowClient, syncProperties, temporalProperties, workflowInstanceService, temporalWorkflowStartService
        );

        service.launchMonitoringCycleWorkflow(7L, "scheduled");

        verify(workflowInstanceService).recordStarting(
                eq(WorkflowType.MONITORING_CYCLE),
                eq(WorkflowBusinessKeyType.SHOP),
                eq("7"),
                anyString()
        );
        verify(workflowInstanceService).attachRunId(anyString(), eq("monitor-run"));
    }

    @Test
    void launchMonitoringWorkflowSkipsWhenActiveRunExists() {
        WorkflowClient workflowClient = mock(WorkflowClient.class);
        SyncProperties syncProperties = new SyncProperties();
        TemporalWorkflowProperties temporalProperties = new TemporalWorkflowProperties();
        WorkflowInstanceService workflowInstanceService = mock(WorkflowInstanceService.class);
        TemporalWorkflowStartService temporalWorkflowStartService = mock(TemporalWorkflowStartService.class);
        WbWorkflowInstanceEntity existing = new WbWorkflowInstanceEntity();
        existing.setStatus(WorkflowInstanceStatus.RUNNING);

        when(workflowInstanceService.findByWorkflowTypeAndBusinessKeyOrNull(
                WorkflowType.MONITORING_CYCLE,
                WorkflowBusinessKeyType.SHOP,
                "7"
        )).thenReturn(existing);

        TemporalDurableWorkflowLauncherService service = new TemporalDurableWorkflowLauncherService(
                workflowClient, syncProperties, temporalProperties, workflowInstanceService, temporalWorkflowStartService
        );

        org.junit.jupiter.api.Assertions.assertFalse(service.launchMonitoringCycleWorkflow(7L, "scheduled"));
        verifyNoInteractions(workflowClient);
    }

    @Test
    void launchResearchRefreshWorkflowUsesSourceBusinessKeyAndStoresRunId() {
        WorkflowClient workflowClient = mock(WorkflowClient.class);
        ResearchSourceRefreshWorkflow workflow = mock(ResearchSourceRefreshWorkflow.class);
        SyncProperties syncProperties = new SyncProperties();
        TemporalWorkflowProperties temporalProperties = new TemporalWorkflowProperties();
        WorkflowInstanceService workflowInstanceService = mock(WorkflowInstanceService.class);
        TemporalWorkflowStartService temporalWorkflowStartService = mock(TemporalWorkflowStartService.class);

        when(workflowClient.newWorkflowStub(eq(ResearchSourceRefreshWorkflow.class), any(WorkflowOptions.class))).thenReturn(workflow);
        when(temporalWorkflowStartService.startResearchSourceRefreshWorkflow(eq(workflow), anyString(), any()))
                .thenReturn(WorkflowExecution.newBuilder().setRunId("research-run").build());

        TemporalDurableWorkflowLauncherService service = new TemporalDurableWorkflowLauncherService(
                workflowClient, syncProperties, temporalProperties, workflowInstanceService, temporalWorkflowStartService
        );

        service.launchResearchSourceRefreshWorkflow(5L, "scheduled");

        verify(workflowInstanceService).recordStarting(
                eq(WorkflowType.RESEARCH_SOURCE_REFRESH),
                eq(WorkflowBusinessKeyType.RESEARCH_SOURCE),
                eq("5"),
                anyString()
        );
        verify(workflowInstanceService).attachRunId(anyString(), eq("research-run"));
    }

    @Test
    void launchDelayedOutcomeReevaluationUsesOutcomeBusinessKeyAndStoresRunId() {
        WorkflowClient workflowClient = mock(WorkflowClient.class);
        DelayedOutcomeReevaluationWorkflow workflow = mock(DelayedOutcomeReevaluationWorkflow.class);
        SyncProperties syncProperties = new SyncProperties();
        TemporalWorkflowProperties temporalProperties = new TemporalWorkflowProperties();
        WorkflowInstanceService workflowInstanceService = mock(WorkflowInstanceService.class);
        TemporalWorkflowStartService temporalWorkflowStartService = mock(TemporalWorkflowStartService.class);

        when(workflowClient.newWorkflowStub(eq(DelayedOutcomeReevaluationWorkflow.class), any(WorkflowOptions.class))).thenReturn(workflow);
        when(temporalWorkflowStartService.startDelayedOutcomeReevaluationWorkflow(eq(workflow), anyString(), any()))
                .thenReturn(WorkflowExecution.newBuilder().setRunId("outcome-run").build());

        TemporalDurableWorkflowLauncherService service = new TemporalDurableWorkflowLauncherService(
                workflowClient, syncProperties, temporalProperties, workflowInstanceService, temporalWorkflowStartService
        );

        service.launchDelayedOutcomeReevaluationWorkflow(15L, "scheduled-after-execution");

        verify(workflowInstanceService).recordStarting(
                eq(WorkflowType.DELAYED_OUTCOME_REEVALUATION),
                eq(WorkflowBusinessKeyType.ACTION_OUTCOME),
                eq("15"),
                eq("delayed-outcome-reevaluation-15")
        );
        verify(workflowInstanceService).attachRunId("delayed-outcome-reevaluation-15", "outcome-run");
    }
}
