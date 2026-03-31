package com.tuandev.wb_agent_be.service;

import org.junit.jupiter.api.Test;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class MonitoringSchedulerTest {

    @Test
    void schedulerDelegatesToMonitoringLoopService() {
        MonitoringWorkflowCoordinatorService service = mock(MonitoringWorkflowCoordinatorService.class);
        MonitoringScheduler scheduler = new MonitoringScheduler(service);

        scheduler.runMonitoringSweep();

        verify(service).enqueueDueMonitoringCycles();
    }
}
