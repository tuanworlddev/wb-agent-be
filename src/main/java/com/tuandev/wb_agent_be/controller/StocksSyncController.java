package com.tuandev.wb_agent_be.controller;

import com.tuandev.wb_agent_be.security.AuthenticatedUser;
import com.tuandev.wb_agent_be.service.ShopSyncOrchestratorService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/shops/{shopId}/sync")
@RequiredArgsConstructor
public class StocksSyncController {

    private final ShopSyncOrchestratorService shopSyncOrchestratorService;

    @PostMapping("/stocks")
    public ResponseEntity<String> syncStocks(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable Long shopId,
            @RequestParam(required = false) Integer sizeLimit,
            @RequestParam(required = false) Integer warehouseLimit) {
        shopSyncOrchestratorService.enqueueStocksForOwner(user.getId(), shopId, sizeLimit, warehouseLimit);
        return ResponseEntity.accepted().body("Stocks sync queued");
    }
}
