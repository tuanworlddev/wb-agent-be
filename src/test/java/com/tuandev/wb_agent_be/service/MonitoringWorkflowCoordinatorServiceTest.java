package com.tuandev.wb_agent_be.service;

import com.tuandev.wb_agent_be.domain.entity.MonitoringStatus;
import com.tuandev.wb_agent_be.domain.entity.ShopStatus;
import com.tuandev.wb_agent_be.domain.entity.WbMonitoringStateEntity;
import com.tuandev.wb_agent_be.domain.entity.WbShopEntity;
import com.tuandev.wb_agent_be.domain.repository.WbMonitoringStateRepository;
import com.tuandev.wb_agent_be.domain.repository.WbShopRepository;
import org.junit.jupiter.api.Test;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import static org.mockito.Mockito.*;

class MonitoringWorkflowCoordinatorServiceTest {

    @Test
    void coordinatorLaunchesOnlyDueActiveShops() {
        WbShopRepository shopRepository = mock(WbShopRepository.class);
        WbMonitoringStateRepository monitoringStateRepository = mock(WbMonitoringStateRepository.class);
        DurableWorkflowLauncherService launcher = mock(DurableWorkflowLauncherService.class);
        MonitoringWorkflowCoordinatorService service = new MonitoringWorkflowCoordinatorService(
                shopRepository, monitoringStateRepository, launcher
        );

        WbShopEntity dueShop = new WbShopEntity();
        dueShop.setShopId(7L);
        dueShop.setStatus(ShopStatus.ACTIVE);
        WbShopEntity futureShop = new WbShopEntity();
        futureShop.setShopId(8L);
        futureShop.setStatus(ShopStatus.ACTIVE);

        WbMonitoringStateEntity futureState = new WbMonitoringStateEntity();
        futureState.setShopId(8L);
        futureState.setStatus(MonitoringStatus.IDLE);
        futureState.setNextExpectedRunAt(OffsetDateTime.now().plusHours(1));

        when(shopRepository.findAllByStatus(ShopStatus.ACTIVE)).thenReturn(List.of(dueShop, futureShop));
        when(monitoringStateRepository.findById(7L)).thenReturn(Optional.empty());
        when(monitoringStateRepository.findById(8L)).thenReturn(Optional.of(futureState));

        service.enqueueDueMonitoringCycles();

        verify(launcher).launchMonitoringCycleWorkflow(7L, "scheduled");
        verify(launcher, never()).launchMonitoringCycleWorkflow(8L, "scheduled");
    }
}
