package com.tuandev.wb_agent_be.service;

import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class MonitoringScheduler {

    private final MonitoringWorkflowCoordinatorService monitoringWorkflowCoordinatorService;

    @Scheduled(
            initialDelayString = "${monitoring.scheduler.initial-delay:PT3M}",
            fixedDelayString = "${monitoring.scheduler.fixed-delay:PT5M}"
    )
    public void runMonitoringSweep() {
        monitoringWorkflowCoordinatorService.enqueueDueMonitoringCycles();
    }
}
