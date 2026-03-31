package com.tuandev.wb_agent_be.service;

import com.tuandev.wb_agent_be.domain.entity.SyncType;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class ShopSyncScheduler {

    private final ShopSyncOrchestratorService shopSyncOrchestratorService;

    @Scheduled(
            fixedDelayString = "${sync.cards.schedule-delay:30m}",
            initialDelayString = "${sync.scheduler.initial-delay:2m}"
    )
    public void scheduleCardsSyncs() {
        shopSyncOrchestratorService.enqueueDueSyncs(SyncType.CARDS);
    }

    @Scheduled(
            fixedDelayString = "${sync.stocks.schedule-delay:10m}",
            initialDelayString = "${sync.scheduler.initial-delay:2m}"
    )
    public void scheduleStocksSyncs() {
        shopSyncOrchestratorService.enqueueDueSyncs(SyncType.STOCKS);
    }

    @Scheduled(
            fixedDelayString = "${sync.analytics.schedule-delay:75m}",
            initialDelayString = "${sync.scheduler.initial-delay:2m}"
    )
    public void scheduleAnalyticsSyncs() {
        shopSyncOrchestratorService.enqueueDueSyncs(SyncType.ANALYTICS);
    }
}
