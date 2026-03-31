package com.tuandev.wb_agent_be.workflow.monitoring;

import com.tuandev.wb_agent_be.service.MonitoringLoopService;
import com.tuandev.wb_agent_be.service.WorkflowInstanceService;
import io.temporal.failure.ApplicationFailure;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

@Component
@RequiredArgsConstructor
public class MonitoringCycleActivitiesImpl implements MonitoringCycleActivities {

    private final MonitoringLoopService monitoringLoopService;
    private final WorkflowInstanceService workflowInstanceService;

    @Override
    public void executeMonitoringCycle(Long shopId) {
        try {
            monitoringLoopService.runMonitoringCycle(shopId);
        } catch (ResponseStatusException ex) {
            if (ex.getStatusCode() == HttpStatus.NOT_FOUND || ex.getStatusCode() == HttpStatus.CONFLICT) {
                throw ApplicationFailure.newNonRetryableFailure(reason(ex), "monitoring-permanent");
            }
            throw ApplicationFailure.newFailure(reason(ex), "monitoring-transient");
        } catch (Exception ex) {
            throw ApplicationFailure.newFailure(reason(ex), "monitoring-transient");
        }
    }

    @Override
    public void markRunning(String workflowId, String currentStep) {
        workflowInstanceService.markRunning(workflowId, currentStep);
    }

    @Override
    public void markCompleted(String workflowId, String currentStep) {
        workflowInstanceService.markCompleted(workflowId, currentStep);
    }

    @Override
    public void markFailed(String workflowId, String currentStep, String reason) {
        workflowInstanceService.markFailed(workflowId, currentStep, reason);
    }

    private String reason(ResponseStatusException ex) {
        return ex.getReason() == null || ex.getReason().isBlank() ? "Monitoring workflow failed" : ex.getReason();
    }

    private String reason(Exception ex) {
        return ex.getMessage() == null || ex.getMessage().isBlank() ? "Monitoring workflow failed" : ex.getMessage();
    }
}
