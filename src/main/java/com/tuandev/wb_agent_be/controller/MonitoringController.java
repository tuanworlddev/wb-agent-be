package com.tuandev.wb_agent_be.controller;

import com.tuandev.wb_agent_be.domain.dto.monitoring.MonitoringStatusResponse;
import com.tuandev.wb_agent_be.security.AuthenticatedUser;
import com.tuandev.wb_agent_be.service.MonitoringLoopService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/shops/{shopId}/monitoring-status")
@RequiredArgsConstructor
public class MonitoringController {

    private final MonitoringLoopService monitoringLoopService;

    @GetMapping
    public ResponseEntity<MonitoringStatusResponse> getMonitoringStatus(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable Long shopId) {
        return ResponseEntity.ok(monitoringLoopService.getStatusForOwner(user.getId(), shopId));
    }
}
