package com.tuandev.wb_agent_be.controller;

import com.tuandev.wb_agent_be.domain.dto.research.ResearchSourceListResponse;
import com.tuandev.wb_agent_be.domain.dto.research.ResearchSourceResponse;
import com.tuandev.wb_agent_be.domain.dto.research.ResearchSourceUpsertRequest;
import com.tuandev.wb_agent_be.domain.entity.ResearchIngestionStatus;
import com.tuandev.wb_agent_be.domain.entity.ResearchSourceType;
import com.tuandev.wb_agent_be.security.AuthenticatedUser;
import com.tuandev.wb_agent_be.service.ResearchIngestionService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/research-sources")
@RequiredArgsConstructor
@PreAuthorize("hasAuthority('ROLE_ADMIN')")
public class AdminResearchSourceController {

    private final ResearchIngestionService researchIngestionService;

    @GetMapping
    public ResponseEntity<ResearchSourceListResponse> listSources(
            @RequestParam(required = false) ResearchSourceType sourceType,
            @RequestParam(required = false) ResearchIngestionStatus ingestionStatus,
            @RequestParam(required = false) Boolean enabled) {
        return ResponseEntity.ok(researchIngestionService.listSources(sourceType, ingestionStatus, enabled));
    }

    @GetMapping("/{sourceId}")
    public ResponseEntity<ResearchSourceResponse> getSource(@PathVariable Long sourceId) {
        return ResponseEntity.ok(researchIngestionService.getSource(sourceId));
    }

    @PostMapping
    public ResponseEntity<ResearchSourceResponse> upsertSource(
            @AuthenticationPrincipal AuthenticatedUser user,
            @RequestBody ResearchSourceUpsertRequest request) {
        ResearchIngestionService.UpsertSourceResult result = researchIngestionService.upsertSource(user.getId(), request);
        return ResponseEntity.status(result.created() ? HttpStatus.CREATED : HttpStatus.OK).body(result.response());
    }

    @PutMapping("/{sourceId}")
    public ResponseEntity<ResearchSourceResponse> updateSource(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable Long sourceId,
            @RequestBody ResearchSourceUpsertRequest request) {
        ResearchSourceUpsertRequest normalized = new ResearchSourceUpsertRequest(
                request.sourceType(),
                request.sourceReference(),
                request.title(),
                request.enabled(),
                request.metadata()
        );
        ResearchSourceResponse response = researchIngestionService.updateSource(user.getId(), sourceId, normalized);
        return ResponseEntity.ok(response);
    }

    @DeleteMapping("/{sourceId}")
    public ResponseEntity<Void> disableSource(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable Long sourceId) {
        researchIngestionService.disableSource(user.getId(), sourceId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{sourceId}/ingest")
    public ResponseEntity<ResearchSourceResponse> ingestSource(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable Long sourceId) {
        return ResponseEntity.ok(researchIngestionService.ingestSource(user.getId(), sourceId));
    }
}
