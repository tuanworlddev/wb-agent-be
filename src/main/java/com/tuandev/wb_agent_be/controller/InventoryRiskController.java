package com.tuandev.wb_agent_be.controller;

import com.tuandev.wb_agent_be.domain.dto.inventory.InventoryRiskListResponse;
import com.tuandev.wb_agent_be.domain.dto.inventory.InventoryRiskSort;
import com.tuandev.wb_agent_be.domain.entity.InventoryRiskType;
import com.tuandev.wb_agent_be.security.AuthenticatedUser;
import com.tuandev.wb_agent_be.service.InventoryRiskService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/shops/{shopId}/inventory-risks")
@RequiredArgsConstructor
public class InventoryRiskController {

    private final InventoryRiskService inventoryRiskService;

    @GetMapping
    public ResponseEntity<InventoryRiskListResponse> listInventoryRisks(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable Long shopId,
            @RequestParam(required = false) InventoryRiskType type,
            @RequestParam(required = false) Boolean activeOnly,
            @RequestParam(defaultValue = "SCORE_DESC") InventoryRiskSort sort,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ResponseEntity.ok(inventoryRiskService.listRisks(
                user.getId(),
                shopId,
                type,
                activeOnly,
                sort,
                page,
                size
        ));
    }
}
