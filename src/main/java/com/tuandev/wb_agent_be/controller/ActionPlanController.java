package com.tuandev.wb_agent_be.controller;

import com.tuandev.wb_agent_be.domain.dto.action.ActionPlanCreateRequest;
import com.tuandev.wb_agent_be.domain.dto.action.ActionPlanListResponse;
import com.tuandev.wb_agent_be.domain.dto.action.ActionPlanResponse;
import com.tuandev.wb_agent_be.domain.dto.action.ActionPlanSort;
import com.tuandev.wb_agent_be.domain.entity.ActionPlanIntent;
import com.tuandev.wb_agent_be.domain.entity.ActionPlanRiskLevel;
import com.tuandev.wb_agent_be.domain.entity.ActionPlanSourceType;
import com.tuandev.wb_agent_be.domain.entity.ActionPlanStatus;
import com.tuandev.wb_agent_be.domain.entity.ActionExecutionMode;
import com.tuandev.wb_agent_be.domain.entity.ActionType;
import com.tuandev.wb_agent_be.security.AuthenticatedUser;
import com.tuandev.wb_agent_be.service.ActionPlanService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/shops/{shopId}/action-plans")
@RequiredArgsConstructor
public class ActionPlanController {

    private final ActionPlanService actionPlanService;

    @PostMapping
    public ResponseEntity<ActionPlanResponse> createActionPlan(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable Long shopId,
            @Valid @RequestBody ActionPlanCreateRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(actionPlanService.createActionPlan(user.getId(), shopId, request));
    }

    @GetMapping
    public ResponseEntity<ActionPlanListResponse> listActionPlans(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable Long shopId,
            @RequestParam(required = false) ActionPlanStatus status,
            @RequestParam(required = false) ActionType actionType,
            @RequestParam(required = false) ActionPlanIntent intent,
            @RequestParam(required = false) ActionPlanRiskLevel riskLevel,
            @RequestParam(required = false) ActionExecutionMode executionMode,
            @RequestParam(required = false) ActionPlanSourceType sourceType,
            @RequestParam(required = false) String linkedProblemType,
            @RequestParam(required = false) String linkedRecommendationIntent,
            @RequestParam(required = false) Long nmId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate createdFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate createdTo,
            @RequestParam(defaultValue = "CREATED_AT_DESC") ActionPlanSort sort,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(actionPlanService.listActionPlans(
                user.getId(),
                shopId,
                status,
                actionType,
                intent,
                riskLevel,
                executionMode,
                sourceType,
                linkedProblemType,
                linkedRecommendationIntent,
                nmId,
                createdFrom,
                createdTo,
                sort,
                page,
                size
        ));
    }

    @GetMapping("/{actionPlanId}")
    public ResponseEntity<ActionPlanResponse> getActionPlan(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable Long shopId,
            @PathVariable Long actionPlanId) {
        return ResponseEntity.ok(actionPlanService.getActionPlan(user.getId(), shopId, actionPlanId));
    }

    @PatchMapping("/{actionPlanId}/approve")
    public ResponseEntity<ActionPlanResponse> approveActionPlan(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable Long shopId,
            @PathVariable Long actionPlanId) {
        return ResponseEntity.ok(actionPlanService.approveActionPlan(user.getId(), shopId, actionPlanId));
    }

    @PatchMapping("/{actionPlanId}/reject")
    public ResponseEntity<ActionPlanResponse> rejectActionPlan(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable Long shopId,
            @PathVariable Long actionPlanId) {
        return ResponseEntity.ok(actionPlanService.rejectActionPlan(user.getId(), shopId, actionPlanId));
    }

    @PatchMapping("/{actionPlanId}/dismiss")
    public ResponseEntity<ActionPlanResponse> dismissActionPlan(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable Long shopId,
            @PathVariable Long actionPlanId) {
        return ResponseEntity.ok(actionPlanService.dismissActionPlan(user.getId(), shopId, actionPlanId));
    }

    @PatchMapping("/{actionPlanId}/complete")
    public ResponseEntity<ActionPlanResponse> completeActionPlan(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable Long shopId,
            @PathVariable Long actionPlanId) {
        return ResponseEntity.ok(actionPlanService.completeActionPlan(user.getId(), shopId, actionPlanId));
    }
}
