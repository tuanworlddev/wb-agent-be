package com.tuandev.wb_agent_be.controller;

import com.tuandev.wb_agent_be.domain.dto.seo.SeoOpportunityListResponse;
import com.tuandev.wb_agent_be.domain.dto.seo.SeoOpportunitySort;
import com.tuandev.wb_agent_be.domain.entity.SeoOpportunityType;
import com.tuandev.wb_agent_be.security.AuthenticatedUser;
import com.tuandev.wb_agent_be.service.SeoOpportunityService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/shops/{shopId}/seo-opportunities")
@RequiredArgsConstructor
public class SeoOpportunityController {

    private final SeoOpportunityService seoOpportunityService;

    @GetMapping
    public ResponseEntity<SeoOpportunityListResponse> listSeoOpportunities(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable Long shopId,
            @RequestParam(required = false) SeoOpportunityType type,
            @RequestParam(required = false) Integer minScore,
            @RequestParam(required = false) Boolean activeOnly,
            @RequestParam(defaultValue = "SCORE_DESC") SeoOpportunitySort sort,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(seoOpportunityService.listOpportunities(
                user.getId(),
                shopId,
                type,
                minScore,
                activeOnly,
                sort,
                page,
                size
        ));
    }
}
