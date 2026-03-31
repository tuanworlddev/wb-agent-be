package com.tuandev.wb_agent_be.service;

import com.tuandev.wb_agent_be.config.SyncProperties;
import com.tuandev.wb_agent_be.domain.dto.sync.SyncOverviewResponse;
import com.tuandev.wb_agent_be.domain.dto.sync.SyncRefreshResponse;
import com.tuandev.wb_agent_be.domain.entity.ShopStatus;
import com.tuandev.wb_agent_be.domain.entity.SyncStatus;
import com.tuandev.wb_agent_be.domain.entity.SyncType;
import com.tuandev.wb_agent_be.domain.entity.WbShopEntity;
import com.tuandev.wb_agent_be.domain.entity.WbSyncStateEntity;
import com.tuandev.wb_agent_be.domain.repository.WbShopRepository;
import com.tuandev.wb_agent_be.domain.repository.WbSyncStateRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.task.TaskExecutor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

@Service
@RequiredArgsConstructor
@Slf4j
public class ShopSyncOrchestratorService {

    private final ShopService shopService;
    private final WbShopRepository shopRepository;
    private final WbSyncStateRepository syncStateRepository;
    private final ShopSyncStateService syncStateService;
    private final CardsSyncService cardsSyncService;
    private final StocksSyncService stocksSyncService;
    private final AnalyticsSyncService analyticsSyncService;
    private final SyncProperties syncProperties;

    @Qualifier("shopSyncTaskExecutor")
    private final TaskExecutor shopSyncTaskExecutor;

    public SyncOverviewResponse getOverviewForOwner(Long userId, Long shopId) {
        shopService.getOwnedShopOrThrow(userId, shopId);
        return syncStateService.buildOverview(shopId);
    }

    public SyncRefreshResponse enqueueCardsForOwner(Long userId, Long shopId, int limit, boolean onePage) {
        shopService.getOwnedShopOrThrow(userId, shopId);
        List<String> queued = new ArrayList<>();
        if (enqueueCardsJob(shopId, limit, onePage, "manual")) {
            queued.add(SyncType.CARDS.syncName());
        }
        return new SyncRefreshResponse("cards", queued, syncStateService.buildOverview(shopId));
    }

    public SyncRefreshResponse enqueueStocksForOwner(Long userId, Long shopId, Integer sizeLimit, Integer warehouseLimit) {
        shopService.getOwnedShopOrThrow(userId, shopId);
        List<String> queued = new ArrayList<>();
        if (enqueueStocksJob(shopId, sizeLimit, warehouseLimit, "manual")) {
            queued.add(SyncType.STOCKS.syncName());
        }
        return new SyncRefreshResponse("stocks", queued, syncStateService.buildOverview(shopId));
    }

    public SyncRefreshResponse enqueueAnalyticsForOwner(Long userId, Long shopId, int limit, int periodDays, boolean onePage) {
        shopService.getOwnedShopOrThrow(userId, shopId);
        List<String> queued = new ArrayList<>();
        if (enqueueAnalyticsJob(shopId, limit, periodDays, onePage, "manual")) {
            queued.add(SyncType.ANALYTICS.syncName());
        }
        return new SyncRefreshResponse("analytics", queued, syncStateService.buildOverview(shopId));
    }

    public SyncRefreshResponse refreshForPage(Long userId, Long shopId, String scope) {
        shopService.getOwnedShopOrThrow(userId, shopId);
        List<String> queued = new ArrayList<>(enqueueRefreshes(shopId, scope));
        return new SyncRefreshResponse(scope, queued, syncStateService.buildOverview(shopId));
    }

    public List<String> refreshForShop(Long shopId, String scope) {
        shopService.getShopOrThrow(shopId);
        return new ArrayList<>(enqueueRefreshes(shopId, scope));
    }

    public void enqueueInitialSync(Long shopId) {
        WbShopEntity shop = shopRepository.findById(shopId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Shop not found"));
        if (shop.getStatus() != ShopStatus.ACTIVE) {
            return;
        }

        if (!canQueue(shopId, SyncType.CARDS)) {
            return;
        }

        syncStateService.markQueued(shopId, SyncType.CARDS, OffsetDateTime.now());
        shopSyncTaskExecutor.execute(() -> {
            try {
                cardsSyncService.syncCardsForShop(
                        shopId,
                        syncProperties.getCards().getDefaultLimit(),
                        syncProperties.getCards().isDefaultOnePage()
                );
                stocksSyncService.syncStocksForShop(
                        shopId,
                        syncProperties.getStocks().getDefaultSizeLimit(),
                        syncProperties.getStocks().getDefaultWarehouseLimit()
                );
                analyticsSyncService.syncAnalyticsForShop(
                        shopId,
                        syncProperties.getAnalytics().getDefaultLimit(),
                        syncProperties.getAnalytics().getDefaultPeriodDays(),
                        syncProperties.getAnalytics().isDefaultOnePage()
                );
            } catch (Exception ex) {
                log.warn("Initial shop sync chain stopped for shop {}", shopId, ex);
                markFailedIfStillRunning(shopId, SyncType.CARDS);
            }
        });
    }

    public void enqueueDueSyncs(SyncType syncType) {
        OffsetDateTime now = OffsetDateTime.now();
        for (WbShopEntity shop : shopRepository.findAllByStatus(ShopStatus.ACTIVE)) {
            Long shopId = shop.getShopId();
            if (!isDue(shopId, syncType, now)) {
                continue;
            }

            switch (syncType) {
                case CARDS -> enqueueCardsJob(
                        shopId,
                        syncProperties.getCards().getDefaultLimit(),
                        syncProperties.getCards().isDefaultOnePage(),
                        "scheduled"
                );
                case STOCKS -> {
                    if (hasSuccessfulCards(shopId)) {
                        enqueueStocksJob(
                                shopId,
                                syncProperties.getStocks().getDefaultSizeLimit(),
                                syncProperties.getStocks().getDefaultWarehouseLimit(),
                                "scheduled"
                        );
                    }
                }
                case ANALYTICS -> enqueueAnalyticsJob(
                        shopId,
                        syncProperties.getAnalytics().getDefaultLimit(),
                        syncProperties.getAnalytics().getDefaultPeriodDays(),
                        syncProperties.getAnalytics().isDefaultOnePage(),
                        "scheduled"
                );
            }
        }
    }

    private Set<String> enqueueRefreshes(Long shopId, String scope) {
        String normalizedScope = scope == null ? "dashboard" : scope.toLowerCase(Locale.ROOT);
        Set<String> queued = new LinkedHashSet<>();
        OffsetDateTime now = OffsetDateTime.now();

        WbSyncStateEntity cardsState = findState(shopId, SyncType.CARDS);
        WbSyncStateEntity stocksState = findState(shopId, SyncType.STOCKS);
        WbSyncStateEntity analyticsState = findState(shopId, SyncType.ANALYTICS);

        boolean cardsAvailable = cardsState != null && cardsState.getLastSuccessfulSyncAt() != null;

        if (needsCardsRefresh(normalizedScope)
                && syncStateService.isStaleOrNeverSynced(SyncType.CARDS, cardsState, now)
                && enqueueCardsJob(shopId, syncProperties.getCards().getDefaultLimit(), false, "interactive:" + normalizedScope)) {
            queued.add(SyncType.CARDS.syncName());
            cardsAvailable = cardsState != null && cardsState.getLastSuccessfulSyncAt() != null;
        }

        if (needsStocksRefresh(normalizedScope)
                && cardsAvailable
                && syncStateService.isStaleOrNeverSynced(SyncType.STOCKS, stocksState, now)
                && enqueueStocksJob(
                shopId,
                syncProperties.getStocks().getDefaultSizeLimit(),
                syncProperties.getStocks().getDefaultWarehouseLimit(),
                "interactive:" + normalizedScope
        )) {
            queued.add(SyncType.STOCKS.syncName());
        }

        if (needsAnalyticsRefresh(normalizedScope)
                && syncStateService.isStaleOrNeverSynced(SyncType.ANALYTICS, analyticsState, now)
                && enqueueAnalyticsJob(
                shopId,
                syncProperties.getAnalytics().getDefaultLimit(),
                syncProperties.getAnalytics().getDefaultPeriodDays(),
                false,
                "interactive:" + normalizedScope
        )) {
            queued.add(SyncType.ANALYTICS.syncName());
        }

        return queued;
    }

    private boolean needsCardsRefresh(String scope) {
        return switch (scope) {
            case "dashboard", "inventory", "recommendations", "seo", "ads", "seasonal" -> true;
            default -> false;
        };
    }

    private boolean needsStocksRefresh(String scope) {
        return switch (scope) {
            case "dashboard", "inventory", "recommendations", "seo", "ads", "seasonal" -> true;
            default -> false;
        };
    }

    private boolean needsAnalyticsRefresh(String scope) {
        return switch (scope) {
            case "dashboard", "analytics", "ai", "recommendations", "seo", "ads", "seasonal" -> true;
            default -> false;
        };
    }

    private boolean hasSuccessfulCards(Long shopId) {
        WbSyncStateEntity state = findState(shopId, SyncType.CARDS);
        return state != null && state.getLastSuccessfulSyncAt() != null;
    }

    private boolean isDue(Long shopId, SyncType syncType, OffsetDateTime now) {
        WbSyncStateEntity state = findState(shopId, syncType);
        if (state == null || state.getLastSuccessfulSyncAt() == null) {
            return true;
        }
        if (syncStateService.isSyncing(state, now)) {
            return false;
        }
        if (state.getNextScheduledAt() != null && !state.getNextScheduledAt().isAfter(now)) {
            return true;
        }
        return state.getStatus() == SyncStatus.FAILED && state.getNextScheduledAt() != null && !state.getNextScheduledAt().isAfter(now);
    }

    private boolean enqueueCardsJob(Long shopId, int limit, boolean onePage, String reason) {
        return submitJob(shopId, SyncType.CARDS, reason, () -> cardsSyncService.syncCardsForShop(shopId, limit, onePage));
    }

    private boolean enqueueStocksJob(Long shopId, Integer sizeLimit, Integer warehouseLimit, String reason) {
        return submitJob(shopId, SyncType.STOCKS, reason, () -> stocksSyncService.syncStocksForShop(shopId, sizeLimit, warehouseLimit));
    }

    private boolean enqueueAnalyticsJob(Long shopId, int limit, int periodDays, boolean onePage, String reason) {
        return submitJob(shopId, SyncType.ANALYTICS, reason, () -> analyticsSyncService.syncAnalyticsForShop(shopId, limit, periodDays, onePage));
    }

    private boolean submitJob(Long shopId, SyncType syncType, String reason, Runnable runnable) {
        if (!canQueue(shopId, syncType)) {
            return false;
        }

        syncStateService.markQueued(shopId, syncType, OffsetDateTime.now());
        shopSyncTaskExecutor.execute(() -> {
            try {
                log.info("Enqueued {} sync for shop {} ({})", syncType.syncName(), shopId, reason);
                runnable.run();
            } catch (Exception ex) {
                log.warn("Background {} sync failed for shop {}", syncType.syncName(), shopId, ex);
                markFailedIfStillRunning(shopId, syncType);
            }
        });
        return true;
    }

    private boolean canQueue(Long shopId, SyncType syncType) {
        WbSyncStateEntity state = findState(shopId, syncType);
        return !syncStateService.isSyncing(state, OffsetDateTime.now());
    }

    private void markFailedIfStillRunning(Long shopId, SyncType syncType) {
        WbSyncStateEntity state = findState(shopId, syncType);
        if (state != null && state.getStatus() == SyncStatus.IN_PROGRESS) {
            syncStateService.markFailed(shopId, syncType, OffsetDateTime.now());
        }
    }

    private WbSyncStateEntity findState(Long shopId, SyncType syncType) {
        return syncStateRepository.findByShopIdAndSyncName(shopId, syncType.syncName()).orElse(null);
    }
}
