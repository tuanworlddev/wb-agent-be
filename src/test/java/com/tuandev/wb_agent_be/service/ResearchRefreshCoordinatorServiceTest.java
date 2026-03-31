package com.tuandev.wb_agent_be.service;

import com.tuandev.wb_agent_be.config.ResearchIngestionProperties;
import com.tuandev.wb_agent_be.domain.entity.ResearchIngestionStatus;
import com.tuandev.wb_agent_be.domain.entity.ResearchSourceType;
import com.tuandev.wb_agent_be.domain.entity.WbResearchSourceEntity;
import com.tuandev.wb_agent_be.domain.repository.WbResearchSourceRepository;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;

import static org.mockito.Mockito.*;

class ResearchRefreshCoordinatorServiceTest {

    @Test
    void coordinatorLaunchesOnlyDueAllowedSources() {
        WbResearchSourceRepository sourceRepository = mock(WbResearchSourceRepository.class);
        ResearchIngestionProperties properties = new ResearchIngestionProperties();
        properties.setRefreshInterval(Duration.ofHours(24));
        ControlPlaneService controlPlaneService = mock(ControlPlaneService.class);
        DurableWorkflowLauncherService launcher = mock(DurableWorkflowLauncherService.class);
        ResearchRefreshCoordinatorService service = new ResearchRefreshCoordinatorService(
                sourceRepository, properties, controlPlaneService, launcher
        );

        WbResearchSourceEntity dueSource = new WbResearchSourceEntity();
        dueSource.setId(3L);
        dueSource.setEnabled(true);
        dueSource.setSourceType(ResearchSourceType.INTERNAL_DOCUMENT);
        dueSource.setIndexedAt(OffsetDateTime.now().minusDays(2));
        dueSource.setIngestionStatus(ResearchIngestionStatus.INDEXED);

        WbResearchSourceEntity freshSource = new WbResearchSourceEntity();
        freshSource.setId(4L);
        freshSource.setEnabled(true);
        freshSource.setSourceType(ResearchSourceType.INTERNAL_DOCUMENT);
        freshSource.setIndexedAt(OffsetDateTime.now());
        freshSource.setIngestionStatus(ResearchIngestionStatus.INDEXED);

        when(controlPlaneService.isFeatureEnabled(any())).thenReturn(true);
        when(controlPlaneService.isResearchSourceAllowed(ResearchSourceType.INTERNAL_DOCUMENT)).thenReturn(true);
        when(sourceRepository.findAllByEnabledOrderByUpdatedAtDesc(true)).thenReturn(List.of(dueSource, freshSource));

        service.enqueueDueSourceRefreshes();

        verify(launcher).launchResearchSourceRefreshWorkflow(3L, "scheduled");
        verify(launcher, never()).launchResearchSourceRefreshWorkflow(4L, "scheduled");
    }
}
