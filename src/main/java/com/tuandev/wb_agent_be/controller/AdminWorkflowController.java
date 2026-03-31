package com.tuandev.wb_agent_be.controller;

import com.tuandev.wb_agent_be.domain.dto.workflow.WorkflowInstanceResponse;
import com.tuandev.wb_agent_be.service.WorkflowInstanceService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/workflows")
@RequiredArgsConstructor
@PreAuthorize("hasAuthority('ROLE_ADMIN')")
public class AdminWorkflowController {

    private final WorkflowInstanceService workflowInstanceService;

    @GetMapping("/shop-bootstrap/{shopId}")
    public ResponseEntity<WorkflowInstanceResponse> getShopBootstrapWorkflow(@PathVariable Long shopId) {
        return ResponseEntity.ok(workflowInstanceService.getShopBootstrapStatus(shopId));
    }

    @GetMapping("/monitoring-cycle/{shopId}")
    public ResponseEntity<WorkflowInstanceResponse> getMonitoringCycleWorkflow(@PathVariable Long shopId) {
        return ResponseEntity.ok(workflowInstanceService.getMonitoringCycleStatus(shopId));
    }

    @GetMapping("/research-source-refresh/{sourceId}")
    public ResponseEntity<WorkflowInstanceResponse> getResearchSourceRefreshWorkflow(@PathVariable Long sourceId) {
        return ResponseEntity.ok(workflowInstanceService.getResearchSourceRefreshStatus(sourceId));
    }

    @GetMapping("/delayed-outcome-reevaluation/{outcomeId}")
    public ResponseEntity<WorkflowInstanceResponse> getDelayedOutcomeReevaluationWorkflow(@PathVariable Long outcomeId) {
        return ResponseEntity.ok(workflowInstanceService.getDelayedOutcomeReevaluationStatus(outcomeId));
    }
}
