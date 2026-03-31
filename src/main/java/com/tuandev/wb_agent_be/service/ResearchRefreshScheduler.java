package com.tuandev.wb_agent_be.service;

import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class ResearchRefreshScheduler {

    private final ResearchRefreshCoordinatorService researchRefreshCoordinatorService;

    @Scheduled(
            initialDelayString = "${research.ingestion.scheduler-initial-delay:PT10M}",
            fixedDelayString = "${research.ingestion.scheduler-fixed-delay:PT30M}"
    )
    public void runResearchRefreshSweep() {
        researchRefreshCoordinatorService.enqueueDueSourceRefreshes();
    }
}
