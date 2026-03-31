package com.tuandev.wb_agent_be.service;

import com.tuandev.wb_agent_be.domain.dto.workflow.WorkflowInstanceResponse;
import com.tuandev.wb_agent_be.domain.entity.WbWorkflowInstanceEntity;
import com.tuandev.wb_agent_be.domain.entity.WorkflowBusinessKeyType;
import com.tuandev.wb_agent_be.domain.entity.WorkflowInstanceStatus;
import com.tuandev.wb_agent_be.domain.entity.WorkflowType;
import com.tuandev.wb_agent_be.domain.repository.WbWorkflowInstanceRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.OffsetDateTime;

@Service
@RequiredArgsConstructor
public class WorkflowInstanceService {

    private final WbWorkflowInstanceRepository workflowInstanceRepository;

    @Transactional
    public WbWorkflowInstanceEntity recordStarting(WorkflowType workflowType,
                                                   WorkflowBusinessKeyType businessKeyType,
                                                   String businessKeyValue,
                                                   String workflowId) {
        OffsetDateTime now = OffsetDateTime.now();
        WbWorkflowInstanceEntity instance = workflowInstanceRepository
                .findByWorkflowTypeAndBusinessKeyTypeAndBusinessKeyValue(workflowType, businessKeyType, businessKeyValue)
                .orElseGet(WbWorkflowInstanceEntity::new);
        instance.setStartedAt(now);
        instance.setWorkflowType(workflowType);
        instance.setBusinessKeyType(businessKeyType);
        instance.setBusinessKeyValue(businessKeyValue);
        instance.setWorkflowId(workflowId);
        instance.setRunId(null);
        instance.setStatus(WorkflowInstanceStatus.STARTING);
        instance.setCurrentStep("starting");
        instance.setLastError(null);
        instance.setCompletedAt(null);
        instance.setUpdatedAt(now);
        return workflowInstanceRepository.save(instance);
    }

    @Transactional
    public void attachRunId(String workflowId, String runId) {
        WbWorkflowInstanceEntity instance = findByWorkflowIdOrThrow(workflowId);
        instance.setRunId(runId);
        instance.setUpdatedAt(OffsetDateTime.now());
        workflowInstanceRepository.save(instance);
    }

    @Transactional
    public void markRunning(String workflowId, String currentStep) {
        WbWorkflowInstanceEntity instance = findByWorkflowIdOrThrow(workflowId);
        instance.setStatus(WorkflowInstanceStatus.RUNNING);
        instance.setCurrentStep(currentStep);
        instance.setLastError(null);
        instance.setUpdatedAt(OffsetDateTime.now());
        workflowInstanceRepository.save(instance);
    }

    @Transactional
    public void markCompleted(String workflowId, String currentStep) {
        OffsetDateTime now = OffsetDateTime.now();
        WbWorkflowInstanceEntity instance = findByWorkflowIdOrThrow(workflowId);
        instance.setStatus(WorkflowInstanceStatus.COMPLETED);
        instance.setCurrentStep(currentStep);
        instance.setLastError(null);
        instance.setCompletedAt(now);
        instance.setUpdatedAt(now);
        workflowInstanceRepository.save(instance);
    }

    @Transactional
    public void markFailed(String workflowId, String currentStep, String lastError) {
        WbWorkflowInstanceEntity instance = findByWorkflowIdOrThrow(workflowId);
        instance.setStatus(WorkflowInstanceStatus.FAILED);
        instance.setCurrentStep(currentStep);
        instance.setLastError(sanitize(lastError));
        instance.setUpdatedAt(OffsetDateTime.now());
        workflowInstanceRepository.save(instance);
    }

    @Transactional(readOnly = true)
    public WorkflowInstanceResponse getShopBootstrapStatus(Long shopId) {
        return getStatus(WorkflowType.SHOP_BOOTSTRAP, WorkflowBusinessKeyType.SHOP, String.valueOf(shopId));
    }

    @Transactional(readOnly = true)
    public WorkflowInstanceResponse getMonitoringCycleStatus(Long shopId) {
        return getStatus(WorkflowType.MONITORING_CYCLE, WorkflowBusinessKeyType.SHOP, String.valueOf(shopId));
    }

    @Transactional(readOnly = true)
    public WorkflowInstanceResponse getResearchSourceRefreshStatus(Long sourceId) {
        return getStatus(WorkflowType.RESEARCH_SOURCE_REFRESH, WorkflowBusinessKeyType.RESEARCH_SOURCE, String.valueOf(sourceId));
    }

    @Transactional(readOnly = true)
    public WorkflowInstanceResponse getDelayedOutcomeReevaluationStatus(Long outcomeId) {
        return getStatus(WorkflowType.DELAYED_OUTCOME_REEVALUATION, WorkflowBusinessKeyType.ACTION_OUTCOME, String.valueOf(outcomeId));
    }

    @Transactional(readOnly = true)
    public WbWorkflowInstanceEntity findByWorkflowTypeAndShopIdOrThrow(WorkflowType workflowType, Long shopId) {
        return workflowInstanceRepository
                .findByWorkflowTypeAndBusinessKeyTypeAndBusinessKeyValue(
                        workflowType,
                        WorkflowBusinessKeyType.SHOP,
                        String.valueOf(shopId)
                )
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Workflow instance not found"));
    }

    @Transactional(readOnly = true)
    public WbWorkflowInstanceEntity findByWorkflowTypeAndShopIdOrNull(WorkflowType workflowType, Long shopId) {
        return workflowInstanceRepository
                .findByWorkflowTypeAndBusinessKeyTypeAndBusinessKeyValue(
                        workflowType,
                        WorkflowBusinessKeyType.SHOP,
                        String.valueOf(shopId)
                )
                .orElse(null);
    }

    @Transactional(readOnly = true)
    public WbWorkflowInstanceEntity findByWorkflowTypeAndBusinessKeyOrNull(WorkflowType workflowType,
                                                                           WorkflowBusinessKeyType businessKeyType,
                                                                           String businessKeyValue) {
        return workflowInstanceRepository
                .findByWorkflowTypeAndBusinessKeyTypeAndBusinessKeyValue(
                        workflowType,
                        businessKeyType,
                        businessKeyValue
                )
                .orElse(null);
    }

    @Transactional(readOnly = true)
    public WorkflowInstanceResponse getStatus(WorkflowType workflowType,
                                              WorkflowBusinessKeyType businessKeyType,
                                              String businessKeyValue) {
        WbWorkflowInstanceEntity instance = workflowInstanceRepository
                .findByWorkflowTypeAndBusinessKeyTypeAndBusinessKeyValue(
                        workflowType,
                        businessKeyType,
                        businessKeyValue
                )
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Workflow instance not found"));
        return toResponse(instance);
    }

    private WbWorkflowInstanceEntity findByWorkflowIdOrThrow(String workflowId) {
        return workflowInstanceRepository.findByWorkflowId(workflowId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Workflow instance not found"));
    }

    private WorkflowInstanceResponse toResponse(WbWorkflowInstanceEntity instance) {
        return new WorkflowInstanceResponse(
                instance.getWorkflowType(),
                instance.getWorkflowId(),
                instance.getRunId(),
                instance.getStatus(),
                instance.getCurrentStep(),
                format(instance.getStartedAt()),
                format(instance.getUpdatedAt()),
                format(instance.getCompletedAt()),
                instance.getLastError()
        );
    }

    private String format(OffsetDateTime value) {
        return value == null ? null : value.toString();
    }

    private String sanitize(String value) {
        if (value == null || value.isBlank()) {
            return "Unknown workflow failure";
        }
        return value.length() <= 1000 ? value : value.substring(0, 1000);
    }
}
