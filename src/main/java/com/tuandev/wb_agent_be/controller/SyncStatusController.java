package com.tuandev.wb_agent_be.controller;

import com.tuandev.wb_agent_be.domain.dto.sync.SyncOverviewResponse;
import com.tuandev.wb_agent_be.domain.dto.sync.SyncRefreshResponse;
import com.tuandev.wb_agent_be.security.AuthenticatedUser;
import com.tuandev.wb_agent_be.service.ShopSyncOrchestratorService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/shops/{shopId}/sync")
@RequiredArgsConstructor
public class SyncStatusController {

    private final ShopSyncOrchestratorService shopSyncOrchestratorService;

    @GetMapping("/status")
    public ResponseEntity<SyncOverviewResponse> getStatus(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable Long shopId) {
        return ResponseEntity.ok(shopSyncOrchestratorService.getOverviewForOwner(user.getId(), shopId));
    }

    @PostMapping("/refresh")
    public ResponseEntity<SyncRefreshResponse> refreshForPage(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable Long shopId,
            @RequestParam(defaultValue = "dashboard") String scope) {
        return ResponseEntity.accepted()
                .body(shopSyncOrchestratorService.refreshForPage(user.getId(), shopId, scope));
    }
}
