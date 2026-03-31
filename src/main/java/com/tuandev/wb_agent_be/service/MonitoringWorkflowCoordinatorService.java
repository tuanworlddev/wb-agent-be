package com.tuandev.wb_agent_be.service;

import com.tuandev.wb_agent_be.domain.entity.ShopStatus;
import com.tuandev.wb_agent_be.domain.entity.WbMonitoringStateEntity;
import com.tuandev.wb_agent_be.domain.entity.WbShopEntity;
import com.tuandev.wb_agent_be.domain.repository.WbMonitoringStateRepository;
import com.tuandev.wb_agent_be.domain.repository.WbShopRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.OffsetDateTime;

@Service
@RequiredArgsConstructor
public class MonitoringWorkflowCoordinatorService {

    private final WbShopRepository shopRepository;
    private final WbMonitoringStateRepository monitoringStateRepository;
    private final DurableWorkflowLauncherService durableWorkflowLauncherService;

    public void enqueueDueMonitoringCycles() {
        OffsetDateTime now = OffsetDateTime.now();
        for (WbShopEntity shop : shopRepository.findAllByStatus(ShopStatus.ACTIVE)) {
            WbMonitoringStateEntity state = monitoringStateRepository.findById(shop.getShopId()).orElse(null);
            if (!isDue(state, now)) {
                continue;
            }
            durableWorkflowLauncherService.launchMonitoringCycleWorkflow(shop.getShopId(), "scheduled");
        }
    }

    private boolean isDue(WbMonitoringStateEntity state, OffsetDateTime now) {
        return state == null || state.getNextExpectedRunAt() == null || !state.getNextExpectedRunAt().isAfter(now);
    }
}
