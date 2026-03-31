package com.tuandev.wb_agent_be.controller;

import com.tuandev.wb_agent_be.domain.dto.shop.ShopRequest;
import com.tuandev.wb_agent_be.domain.dto.shop.ShopResponse;
import com.tuandev.wb_agent_be.security.AuthenticatedUser;
import com.tuandev.wb_agent_be.service.DurableWorkflowLauncherService;
import com.tuandev.wb_agent_be.service.ShopService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/shops")
@RequiredArgsConstructor
public class ShopController {

    private final ShopService shopService;
    private final DurableWorkflowLauncherService durableWorkflowLauncherService;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ResponseEntity<ShopResponse> createShop(
            @AuthenticationPrincipal AuthenticatedUser user,
            @Valid @RequestBody ShopRequest request) {
        ShopResponse response = shopService.createShop(user.getId(), request);
        durableWorkflowLauncherService.launchShopBootstrapWorkflow(response.getShopId(), user.getId());
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(response);
    }

    @GetMapping
    public ResponseEntity<List<ShopResponse>> getShops(
            @AuthenticationPrincipal AuthenticatedUser user) {
        return ResponseEntity.ok(shopService.getUserShops(user.getId()));
    }
}
