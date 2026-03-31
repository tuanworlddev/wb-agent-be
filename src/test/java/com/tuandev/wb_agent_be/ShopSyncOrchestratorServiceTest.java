package com.tuandev.wb_agent_be;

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
import com.tuandev.wb_agent_be.service.AnalyticsSyncService;
import com.tuandev.wb_agent_be.service.CardsSyncService;
import com.tuandev.wb_agent_be.service.ShopService;
import com.tuandev.wb_agent_be.service.ShopSyncOrchestratorService;
import com.tuandev.wb_agent_be.service.ShopSyncStateService;
import com.tuandev.wb_agent_be.service.StocksSyncService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.task.TaskExecutor;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertIterableEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ShopSyncOrchestratorServiceTest {

    @Mock
    private ShopService shopService;

    @Mock
    private WbShopRepository shopRepository;

    @Mock
    private WbSyncStateRepository syncStateRepository;

    @Mock
    private ShopSyncStateService syncStateService;

    @Mock
    private CardsSyncService cardsSyncService;

    @Mock
    private StocksSyncService stocksSyncService;

    @Mock
    private AnalyticsSyncService analyticsSyncService;

    @Mock
    private TaskExecutor taskExecutor;

    private ShopSyncOrchestratorService service;

    @BeforeEach
    void setUp() {
        SyncProperties properties = new SyncProperties();
        service = new ShopSyncOrchestratorService(
                shopService,
                shopRepository,
                syncStateRepository,
                syncStateService,
                cardsSyncService,
                stocksSyncService,
                analyticsSyncService,
                properties,
                taskExecutor
        );

        doAnswer(invocation -> {
            Runnable runnable = invocation.getArgument(0);
            runnable.run();
            return null;
        }).when(taskExecutor).execute(any(Runnable.class));
    }

    @Test
    void refreshForPage_queuesOnlyStaleDependenciesForDashboard() {
        Long shopId = 7L;
        when(shopService.getOwnedShopOrThrow(11L, shopId)).thenReturn(mock(WbShopEntity.class));

        WbSyncStateEntity cardsState = state(shopId, SyncType.CARDS, OffsetDateTime.now().minusHours(2));
        WbSyncStateEntity stocksState = state(shopId, SyncType.STOCKS, OffsetDateTime.now().minusMinutes(30));
        WbSyncStateEntity analyticsState = state(shopId, SyncType.ANALYTICS, OffsetDateTime.now().minusDays(1));

        when(syncStateRepository.findByShopIdAndSyncName(shopId, SyncType.CARDS.syncName())).thenReturn(Optional.of(cardsState));
        when(syncStateRepository.findByShopIdAndSyncName(shopId, SyncType.STOCKS.syncName())).thenReturn(Optional.of(stocksState));
        when(syncStateRepository.findByShopIdAndSyncName(shopId, SyncType.ANALYTICS.syncName())).thenReturn(Optional.of(analyticsState));

        when(syncStateService.isSyncing(any(), any())).thenReturn(false);
        when(syncStateService.isStaleOrNeverSynced(eq(SyncType.CARDS), eq(cardsState), any())).thenReturn(true);
        when(syncStateService.isStaleOrNeverSynced(eq(SyncType.STOCKS), eq(stocksState), any())).thenReturn(false);
        when(syncStateService.isStaleOrNeverSynced(eq(SyncType.ANALYTICS), eq(analyticsState), any())).thenReturn(true);
        when(syncStateService.markQueued(eq(shopId), any(), any())).thenAnswer(invocation -> state(shopId, invocation.getArgument(1), OffsetDateTime.now()));
        when(syncStateService.buildOverview(shopId)).thenReturn(overview(shopId, true));

        SyncRefreshResponse response = service.refreshForPage(11L, shopId, "dashboard");

        assertEquals("dashboard", response.scope());
        assertIterableEquals(List.of("cards", "analytics"), response.queuedSyncs());
        verify(cardsSyncService).syncCardsForShop(shopId, 100, false);
        verify(analyticsSyncService).syncAnalyticsForShop(shopId, 100, 30, false);
    }

    @Test
    void enqueueInitialSync_runsCardsThenInventoryThenAnalytics() {
        Long shopId = 15L;
        WbShopEntity shop = WbShopEntity.builder()
                .shopId(shopId)
                .status(ShopStatus.ACTIVE)
                .build();

        when(shopRepository.findById(shopId)).thenReturn(Optional.of(shop));
        when(syncStateRepository.findByShopIdAndSyncName(shopId, SyncType.CARDS.syncName())).thenReturn(Optional.empty());
        when(syncStateService.isSyncing(any(), any())).thenReturn(false);
        when(syncStateService.markQueued(eq(shopId), eq(SyncType.CARDS), any())).thenReturn(state(shopId, SyncType.CARDS, OffsetDateTime.now()));
        doNothing().when(cardsSyncService).syncCardsForShop(shopId, 100, false);
        doNothing().when(stocksSyncService).syncStocksForShop(shopId, null, null);
        doNothing().when(analyticsSyncService).syncAnalyticsForShop(shopId, 100, 30, false);

        service.enqueueInitialSync(shopId);

        verify(cardsSyncService).syncCardsForShop(shopId, 100, false);
        verify(stocksSyncService).syncStocksForShop(shopId, null, null);
        verify(analyticsSyncService).syncAnalyticsForShop(shopId, 100, 30, false);
    }

    private WbSyncStateEntity state(Long shopId, SyncType syncType, OffsetDateTime successAt) {
        WbSyncStateEntity state = new WbSyncStateEntity();
        state.setShopId(shopId);
        state.setSyncName(syncType.syncName());
        state.setStatus(SyncStatus.COMPLETED);
        state.setLastSuccessfulSyncAt(successAt);
        state.setLastAttemptAt(successAt);
        state.setFailureCount(0);
        return state;
    }

    private SyncOverviewResponse overview(Long shopId, boolean complete) {
        SyncOverviewResponse.SyncDetail detail = new SyncOverviewResponse.SyncDetail(
                "cards",
                SyncStatus.COMPLETED,
                OffsetDateTime.now().toString(),
                OffsetDateTime.now().toString(),
                OffsetDateTime.now().plusMinutes(30).toString(),
                OffsetDateTime.now().plusMinutes(30).toString(),
                0,
                false,
                false,
                false
        );
        return new SyncOverviewResponse(shopId, complete, "Initial sync complete", detail, detail, detail);
    }
}
