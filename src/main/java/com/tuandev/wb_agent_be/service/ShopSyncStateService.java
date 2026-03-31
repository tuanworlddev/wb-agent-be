package com.tuandev.wb_agent_be.service;

import com.tuandev.wb_agent_be.config.SyncProperties;
import com.tuandev.wb_agent_be.domain.dto.sync.SyncOverviewResponse;
import com.tuandev.wb_agent_be.domain.entity.SyncStatus;
import com.tuandev.wb_agent_be.domain.entity.SyncType;
import com.tuandev.wb_agent_be.domain.entity.WbSyncStateEntity;
import com.tuandev.wb_agent_be.domain.repository.WbSyncStateRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.OffsetDateTime;

@Service
@RequiredArgsConstructor
public class ShopSyncStateService {

    private final WbSyncStateRepository syncStateRepository;
    private final SyncProperties syncProperties;
    private final ControlPlaneService controlPlaneService;

    @Transactional
    public WbSyncStateEntity getOrCreate(Long shopId, SyncType syncType) {
        return syncStateRepository.findByShopIdAndSyncName(shopId, syncType.syncName())
                .orElseGet(() -> {
                    WbSyncStateEntity state = new WbSyncStateEntity();
                    state.setShopId(shopId);
                    state.setSyncName(syncType.syncName());
                    state.setFailureCount(0);
                    return syncStateRepository.save(state);
                });
    }

    @Transactional
    public WbSyncStateEntity markQueued(Long shopId, SyncType syncType, OffsetDateTime queuedAt) {
        WbSyncStateEntity state = getOrCreate(shopId, syncType);
        state.setStatus(SyncStatus.IN_PROGRESS);
        state.setLastAttemptAt(queuedAt);
        state.setNextScheduledAt(queuedAt.plus(scheduleDelay(syncType)));
        if (state.getFailureCount() == null) {
            state.setFailureCount(0);
        }
        return syncStateRepository.save(state);
    }

    @Transactional
    public WbSyncStateEntity markStarted(Long shopId, SyncType syncType, OffsetDateTime startedAt) {
        WbSyncStateEntity state = getOrCreate(shopId, syncType);
        state.setStatus(SyncStatus.IN_PROGRESS);
        state.setLastAttemptAt(startedAt);
        if (state.getFailureCount() == null) {
            state.setFailureCount(0);
        }
        return syncStateRepository.save(state);
    }

    @Transactional
    public void markCompleted(Long shopId, SyncType syncType, OffsetDateTime completedAt) {
        WbSyncStateEntity state = getOrCreate(shopId, syncType);
        state.setStatus(SyncStatus.COMPLETED);
        state.setLastSuccessfulSyncAt(completedAt);
        state.setLastAttemptAt(completedAt);
        state.setFailureCount(0);
        state.setStaleAfterAt(completedAt.plus(staleAfter(syncType)));
        state.setNextScheduledAt(completedAt.plus(scheduleDelay(syncType)));
        syncStateRepository.save(state);
    }

    @Transactional
    public void markFailed(Long shopId, SyncType syncType, OffsetDateTime failedAt) {
        WbSyncStateEntity state = getOrCreate(shopId, syncType);
        state.setStatus(SyncStatus.FAILED);
        state.setLastAttemptAt(failedAt);
        state.setFailureCount((state.getFailureCount() == null ? 0 : state.getFailureCount()) + 1);
        state.setNextScheduledAt(failedAt.plus(failureBackoff(syncType)));
        syncStateRepository.save(state);
    }

    public boolean isStaleOrNeverSynced(SyncType syncType, WbSyncStateEntity state, OffsetDateTime now) {
        if (state == null || state.getLastSuccessfulSyncAt() == null) {
            return true;
        }
        if (state.getStatus() == SyncStatus.FAILED) {
            return true;
        }
        OffsetDateTime staleAfterAt = state.getStaleAfterAt();
        if (staleAfterAt == null) {
            return state.getLastSuccessfulSyncAt().plus(staleAfter(syncType)).isBefore(now);
        }
        return !staleAfterAt.isAfter(now);
    }

    public boolean isSyncing(WbSyncStateEntity state, OffsetDateTime now) {
        if (state == null || state.getStatus() != SyncStatus.IN_PROGRESS) {
            return false;
        }
        OffsetDateTime lastAttemptAt = state.getLastAttemptAt();
        return lastAttemptAt == null || lastAttemptAt.isAfter(now.minus(stuckWindow()));
    }

    public SyncOverviewResponse buildOverview(Long shopId) {
        OffsetDateTime now = OffsetDateTime.now();
        SyncOverviewResponse.SyncDetail cards = toDetail(shopId, SyncType.CARDS, now);
        SyncOverviewResponse.SyncDetail inventory = toDetail(shopId, SyncType.STOCKS, now);
        SyncOverviewResponse.SyncDetail analytics = toDetail(shopId, SyncType.ANALYTICS, now);

        boolean initialSyncComplete = !cards.neverSynced() && !inventory.neverSynced() && !analytics.neverSynced();

        return new SyncOverviewResponse(
                shopId,
                initialSyncComplete,
                initialSyncPhase(cards, inventory, analytics),
                cards,
                inventory,
                analytics
        );
    }

    public Duration scheduleDelay(SyncType syncType) {
        return controlPlaneService.syncScheduleDelay(syncType, settings(syncType).getScheduleDelay());
    }

    public Duration staleAfter(SyncType syncType) {
        return controlPlaneService.syncStaleAfter(syncType, settings(syncType).getStaleAfter());
    }

    public Duration failureBackoff(SyncType syncType) {
        return settings(syncType).getFailureBackoff();
    }

    public Duration stuckWindow() {
        return syncProperties.getScheduler().getStuckWindow();
    }

    private SyncProperties.SyncSettings settings(SyncType syncType) {
        return switch (syncType) {
            case CARDS -> syncProperties.getCards();
            case STOCKS -> syncProperties.getStocks();
            case ANALYTICS -> syncProperties.getAnalytics();
        };
    }

    private SyncOverviewResponse.SyncDetail toDetail(Long shopId, SyncType syncType, OffsetDateTime now) {
        WbSyncStateEntity state = syncStateRepository.findByShopIdAndSyncName(shopId, syncType.syncName()).orElse(null);
        boolean syncing = isSyncing(state, now);
        boolean neverSynced = state == null || state.getLastSuccessfulSyncAt() == null;
        boolean stale = isStaleOrNeverSynced(syncType, state, now);

        return new SyncOverviewResponse.SyncDetail(
                syncType.syncName(),
                state == null ? null : state.getStatus(),
                format(state == null ? null : state.getLastSuccessfulSyncAt()),
                format(state == null ? null : state.getLastAttemptAt()),
                format(state == null ? null : state.getNextScheduledAt()),
                format(state == null ? null : state.getStaleAfterAt()),
                state == null || state.getFailureCount() == null ? 0 : state.getFailureCount(),
                stale,
                neverSynced,
                syncing
        );
    }

    private String initialSyncPhase(SyncOverviewResponse.SyncDetail cards,
                                    SyncOverviewResponse.SyncDetail inventory,
                                    SyncOverviewResponse.SyncDetail analytics) {
        if (cards.neverSynced() && cards.syncing()) {
            return "Syncing product catalog";
        }
        if (!cards.neverSynced() && inventory.neverSynced() && inventory.syncing()) {
            return "Catalog connected, syncing inventory";
        }
        if (!cards.neverSynced() && !inventory.neverSynced() && analytics.neverSynced() && analytics.syncing()) {
            return "Inventory connected, syncing analytics";
        }
        if (cards.status() == SyncStatus.FAILED && cards.neverSynced()) {
            return "Initial product sync failed";
        }
        if (inventory.status() == SyncStatus.FAILED && inventory.neverSynced()) {
            return "Initial inventory sync failed";
        }
        if (analytics.status() == SyncStatus.FAILED && analytics.neverSynced()) {
            return "Initial analytics sync failed";
        }
        if (cards.neverSynced() || inventory.neverSynced() || analytics.neverSynced()) {
            return "Preparing initial shop sync";
        }
        return "Initial sync complete";
    }

    private String format(OffsetDateTime value) {
        return value == null ? null : value.toString();
    }
}
