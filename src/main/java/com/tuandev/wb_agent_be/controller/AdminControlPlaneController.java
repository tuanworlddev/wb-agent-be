package com.tuandev.wb_agent_be.controller;

import com.tuandev.wb_agent_be.domain.dto.admin.AdminControlPlaneItemResponse;
import com.tuandev.wb_agent_be.domain.dto.admin.AdminControlPlaneListResponse;
import com.tuandev.wb_agent_be.domain.dto.admin.AdminAutopilotPolicyStateResponse;
import com.tuandev.wb_agent_be.domain.dto.admin.AdminControlPlaneUpdateRequest;
import com.tuandev.wb_agent_be.domain.entity.ControlPlaneConfigGroup;
import com.tuandev.wb_agent_be.domain.entity.ControlPlaneConfigKey;
import com.tuandev.wb_agent_be.security.AuthenticatedUser;
import com.tuandev.wb_agent_be.service.AutopilotPolicyService;
import com.tuandev.wb_agent_be.service.ControlPlaneService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/control-plane")
@RequiredArgsConstructor
@PreAuthorize("hasAuthority('ROLE_ADMIN')")
public class AdminControlPlaneController {

    private final ControlPlaneService controlPlaneService;
    private final AutopilotPolicyService autopilotPolicyService;

    @GetMapping("/configs")
    public ResponseEntity<AdminControlPlaneListResponse> listConfigs(
            @RequestParam(required = false) ControlPlaneConfigGroup group) {
        return ResponseEntity.ok(controlPlaneService.listConfigs(group));
    }

    @PutMapping("/configs/{key}")
    public ResponseEntity<AdminControlPlaneItemResponse> updateConfig(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable ControlPlaneConfigKey key,
            @RequestBody AdminControlPlaneUpdateRequest request) {
        return ResponseEntity.ok(controlPlaneService.updateConfig(user.getId(), key, request));
    }

    @GetMapping("/policies")
    public ResponseEntity<AdminControlPlaneListResponse> listPolicies() {
        return ResponseEntity.ok(controlPlaneService.listPolicyConfigs());
    }

    @GetMapping("/autopilot-policy")
    public ResponseEntity<AdminAutopilotPolicyStateResponse> getAutopilotPolicy() {
        return ResponseEntity.ok(autopilotPolicyService.describePolicyState());
    }

    @PutMapping("/policies/{key}")
    public ResponseEntity<AdminControlPlaneItemResponse> updatePolicy(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable ControlPlaneConfigKey key,
            @RequestBody AdminControlPlaneUpdateRequest request) {
        return ResponseEntity.ok(controlPlaneService.updatePolicy(user.getId(), key, request));
    }

    @GetMapping("/feature-flags")
    public ResponseEntity<AdminControlPlaneListResponse> listFeatureFlags() {
        return ResponseEntity.ok(controlPlaneService.listFeatureFlags());
    }

    @PutMapping("/feature-flags/{key}")
    public ResponseEntity<AdminControlPlaneItemResponse> updateFeatureFlag(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable ControlPlaneConfigKey key,
            @RequestBody AdminControlPlaneUpdateRequest request) {
        return ResponseEntity.ok(controlPlaneService.updateFeatureFlag(user.getId(), key, request));
    }
}
