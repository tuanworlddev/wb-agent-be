package com.tuandev.wb_agent_be.service;

import org.junit.jupiter.api.Test;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class ResearchRefreshSchedulerTest {

    @Test
    void schedulerDelegatesToCoordinator() {
        ResearchRefreshCoordinatorService service = mock(ResearchRefreshCoordinatorService.class);
        ResearchRefreshScheduler scheduler = new ResearchRefreshScheduler(service);

        scheduler.runResearchRefreshSweep();

        verify(service).enqueueDueSourceRefreshes();
    }
}
