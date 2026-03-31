package com.tuandev.wb_agent_be.controller;

import com.tuandev.wb_agent_be.domain.dto.problem.SkuProblemListResponse;
import com.tuandev.wb_agent_be.domain.dto.problem.SkuProblemResponse;
import com.tuandev.wb_agent_be.domain.dto.problem.SkuProblemSort;
import com.tuandev.wb_agent_be.domain.dto.problem.SkuProblemSummaryResponse;
import com.tuandev.wb_agent_be.domain.entity.SkuProblemSeverity;
import com.tuandev.wb_agent_be.domain.entity.SkuProblemStatus;
import com.tuandev.wb_agent_be.domain.entity.SkuProblemType;
import com.tuandev.wb_agent_be.security.AuthenticatedUser;
import com.tuandev.wb_agent_be.service.SkuProblemDetectionService;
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
@RequestMapping("/api/shops/{shopId}/sku-problems")
@RequiredArgsConstructor
public class SkuProblemController {

    private final SkuProblemDetectionService skuProblemDetectionService;

    @PostMapping("/recompute")
    public ResponseEntity<SkuProblemSummaryResponse> recompute(@AuthenticationPrincipal AuthenticatedUser user,
                                                               @PathVariable Long shopId) {
        return ResponseEntity.ok(skuProblemDetectionService.recompute(user.getId(), shopId));
    }

    @GetMapping
    public ResponseEntity<SkuProblemListResponse> list(@AuthenticationPrincipal AuthenticatedUser user,
                                                       @PathVariable Long shopId,
                                                       @RequestParam(required = false) SkuProblemType problemType,
                                                       @RequestParam(required = false) SkuProblemSeverity severity,
                                                       @RequestParam(required = false) SkuProblemStatus status,
                                                       @RequestParam(required = false) Long nmId,
                                                       @RequestParam(defaultValue = "SCORE_DESC") SkuProblemSort sort,
                                                       @RequestParam(defaultValue = "0") int page,
                                                       @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(skuProblemDetectionService.listProblems(
                user.getId(),
                shopId,
                problemType,
                severity,
                status,
                nmId,
                sort,
                page,
                size
        ));
    }

    @GetMapping("/summary")
    public ResponseEntity<SkuProblemSummaryResponse> summary(@AuthenticationPrincipal AuthenticatedUser user,
                                                             @PathVariable Long shopId) {
        return ResponseEntity.ok(skuProblemDetectionService.getSummary(user.getId(), shopId));
    }

    @GetMapping("/{id}")
    public ResponseEntity<SkuProblemResponse> detail(@AuthenticationPrincipal AuthenticatedUser user,
                                                     @PathVariable Long shopId,
                                                     @PathVariable Long id) {
        return ResponseEntity.ok(skuProblemDetectionService.getProblem(user.getId(), shopId, id));
    }
}
