package com.tuandev.wb_agent_be.service;

import com.tuandev.wb_agent_be.config.ResearchIngestionProperties;
import com.tuandev.wb_agent_be.domain.entity.ControlPlaneConfigKey;
import com.tuandev.wb_agent_be.domain.entity.ResearchIngestionStatus;
import com.tuandev.wb_agent_be.domain.entity.WbResearchSourceEntity;
import com.tuandev.wb_agent_be.domain.repository.WbResearchSourceRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.OffsetDateTime;

@Service
@RequiredArgsConstructor
public class ResearchRefreshCoordinatorService {

    private final WbResearchSourceRepository researchSourceRepository;
    private final ResearchIngestionProperties researchIngestionProperties;
    private final ControlPlaneService controlPlaneService;
    private final DurableWorkflowLauncherService durableWorkflowLauncherService;

    public void enqueueDueSourceRefreshes() {
        if (!controlPlaneService.isFeatureEnabled(ControlPlaneConfigKey.FEATURE_RESEARCH_INGESTION)) {
            return;
        }

        OffsetDateTime cutoff = OffsetDateTime.now().minus(researchIngestionProperties.getRefreshInterval());
        for (WbResearchSourceEntity source : researchSourceRepository.findAllByEnabledOrderByUpdatedAtDesc(true)) {
            if (!controlPlaneService.isResearchSourceAllowed(source.getSourceType())) {
                continue;
            }
            if (!isDue(source, cutoff)) {
                continue;
            }
            durableWorkflowLauncherService.launchResearchSourceRefreshWorkflow(source.getId(), "scheduled");
        }
    }

    private boolean isDue(WbResearchSourceEntity source, OffsetDateTime cutoff) {
        if (source.getIngestionStatus() == ResearchIngestionStatus.FETCHING) {
            return false;
        }
        if (source.getIndexedAt() == null) {
            return true;
        }
        return source.getIndexedAt().isBefore(cutoff);
    }
}
