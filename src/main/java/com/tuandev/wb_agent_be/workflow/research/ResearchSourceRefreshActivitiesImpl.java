package com.tuandev.wb_agent_be.workflow.research;

import com.tuandev.wb_agent_be.service.ResearchIngestionService;
import com.tuandev.wb_agent_be.service.WorkflowInstanceService;
import io.temporal.failure.ApplicationFailure;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

@Component
@RequiredArgsConstructor
public class ResearchSourceRefreshActivitiesImpl implements ResearchSourceRefreshActivities {

    private final ResearchIngestionService researchIngestionService;
    private final WorkflowInstanceService workflowInstanceService;

    @Override
    public void ingestSource(Long sourceId) {
        try {
            researchIngestionService.ingestSourceAsSystem(sourceId);
        } catch (ResponseStatusException ex) {
            if (ex.getStatusCode() == HttpStatus.BAD_REQUEST
                    || ex.getStatusCode() == HttpStatus.CONFLICT
                    || ex.getStatusCode() == HttpStatus.NOT_FOUND) {
                throw ApplicationFailure.newNonRetryableFailure(reason(ex), "research-refresh-permanent");
            }
            throw ApplicationFailure.newFailure(reason(ex), "research-refresh-transient");
        } catch (Exception ex) {
            throw ApplicationFailure.newFailure(reason(ex), "research-refresh-transient");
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
        return ex.getReason() == null || ex.getReason().isBlank() ? "Research refresh workflow failed" : ex.getReason();
    }

    private String reason(Exception ex) {
        return ex.getMessage() == null || ex.getMessage().isBlank() ? "Research refresh workflow failed" : ex.getMessage();
    }
}
