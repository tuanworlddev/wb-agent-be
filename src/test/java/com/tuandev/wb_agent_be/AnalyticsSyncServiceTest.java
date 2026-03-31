package com.tuandev.wb_agent_be;

import com.tuandev.wb_agent_be.domain.entity.WbShopCredentialsEntity;
import com.tuandev.wb_agent_be.domain.entity.WbShopEntity;
import com.tuandev.wb_agent_be.domain.repository.WbShopCredentialsRepository;
import com.tuandev.wb_agent_be.integration.wb.client.WbApiClient;
import com.tuandev.wb_agent_be.integration.wb.dto.WbAnalyticsHistoryRequest;
import com.tuandev.wb_agent_be.integration.wb.dto.WbAnalyticsHistoryResponse;
import com.tuandev.wb_agent_be.integration.wb.dto.WbAnalyticsPeriodRequest;
import com.tuandev.wb_agent_be.integration.wb.dto.WbAnalyticsProductsResponse;
import com.tuandev.wb_agent_be.service.AnalyticsSyncPersistenceService;
import com.tuandev.wb_agent_be.service.AnalyticsSyncService;
import com.tuandev.wb_agent_be.service.ShopService;
import com.tuandev.wb_agent_be.service.ShopSyncLockService;
import com.tuandev.wb_agent_be.service.WbCredentialsCryptoService;
import com.tuandev.wb_agent_be.service.WbShopRateLimiterService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Mono;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AnalyticsSyncServiceTest {

    @Mock
    private WbApiClient wbApiClient;

    @Mock
    private ShopService shopService;

    @Mock
    private WbShopCredentialsRepository credentialsRepository;

    @Mock
    private WbCredentialsCryptoService credentialsCryptoService;

    @Mock
    private AnalyticsSyncPersistenceService persistenceService;

    @Mock
    private ShopSyncLockService syncLockService;

    @Mock
    private WbShopRateLimiterService rateLimiterService;

    @InjectMocks
    private AnalyticsSyncService analyticsSyncService;

    private static final Long USER_ID = 91L;
    private static final Long SHOP_ID = 12L;

    private WbShopEntity mockShop;
    private WbShopCredentialsEntity mockCreds;

    @BeforeEach
    void setUp() {
        mockShop = new WbShopEntity();
        mockShop.setShopId(SHOP_ID);

        mockCreds = new WbShopCredentialsEntity();
        mockCreds.setWbApiKeyEncrypted("encrypted");

        lenient().when(shopService.getOwnedShopOrThrow(USER_ID, SHOP_ID)).thenReturn(mockShop);
        lenient().when(credentialsRepository.findById(SHOP_ID)).thenReturn(Optional.of(mockCreds));
        lenient().when(credentialsCryptoService.decrypt("encrypted")).thenReturn("analytics-token");
        lenient().when(syncLockService.acquireAnalyticsSyncLock(SHOP_ID)).thenReturn(Optional.of("analytics-lock"));
        lenient().when(persistenceService.startSync(eq(SHOP_ID), any(), any()))
                .thenReturn(new AnalyticsSyncPersistenceService.SyncRunContext(55L, 0));
    }

    @Test
    void syncAnalytics_successfulOnePageSync_persistsAndCompletes() {
        when(wbApiClient.getSalesFunnelProducts(eq("analytics-token"), any(WbAnalyticsPeriodRequest.class)))
                .thenReturn(Mono.just(periodResponse(List.of(product(1001L)), "RUB")));
        when(wbApiClient.getSalesFunnelProductHistory(eq("analytics-token"), any(WbAnalyticsHistoryRequest.class)))
                .thenReturn(Mono.just(List.of(history(1001L, LocalDate.now().minusDays(1)))));
        when(persistenceService.persistPage(eq(SHOP_ID), any(), any(), anyList(), eq("RUB"), anyList(), eq(1), any()))
                .thenReturn(new AnalyticsSyncPersistenceService.PagePersistResult(1, 1));

        analyticsSyncService.syncAnalytics(USER_ID, SHOP_ID, 10, 30, true);

        verify(rateLimiterService, times(2)).acquireAnalyticsPermit(SHOP_ID);
        verify(wbApiClient).getSalesFunnelProducts(eq("analytics-token"), any(WbAnalyticsPeriodRequest.class));
        verify(wbApiClient).getSalesFunnelProductHistory(eq("analytics-token"), any(WbAnalyticsHistoryRequest.class));
        verify(persistenceService).completeSync(55L, SHOP_ID, 1);
        verify(syncLockService).releaseAnalyticsSyncLock(SHOP_ID, "analytics-lock");
    }

    @Test
    void syncAnalytics_usesSavedOffsetWhenResuming() {
        when(persistenceService.startSync(eq(SHOP_ID), any(), any()))
                .thenReturn(new AnalyticsSyncPersistenceService.SyncRunContext(55L, 40));

        ArgumentCaptor<WbAnalyticsPeriodRequest> requestCaptor = ArgumentCaptor.forClass(WbAnalyticsPeriodRequest.class);
        when(wbApiClient.getSalesFunnelProducts(eq("analytics-token"), requestCaptor.capture()))
                .thenReturn(Mono.just(periodResponse(List.of(), "RUB")));

        analyticsSyncService.syncAnalytics(USER_ID, SHOP_ID, 25, 30, false);

        assertEquals(40, requestCaptor.getValue().getOffset());
    }

    @Test
    void syncAnalytics_rejectsConcurrentSyncAttempt() {
        when(syncLockService.acquireAnalyticsSyncLock(SHOP_ID)).thenReturn(Optional.empty());

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> analyticsSyncService.syncAnalytics(USER_ID, SHOP_ID, 10, 30, false)
        );

        assertEquals(409, exception.getStatusCode().value());
        verifyNoInteractions(rateLimiterService, wbApiClient, persistenceService);
    }

    private WbAnalyticsProductsResponse periodResponse(List<WbAnalyticsProductsResponse.ProductAnalytics> products, String currency) {
        WbAnalyticsProductsResponse response = new WbAnalyticsProductsResponse();
        WbAnalyticsProductsResponse.DataPayload dataPayload = new WbAnalyticsProductsResponse.DataPayload();
        dataPayload.setProducts(products);
        dataPayload.setCurrency(currency);
        response.setData(dataPayload);
        return response;
    }

    private WbAnalyticsProductsResponse.ProductAnalytics product(Long nmId) {
        WbAnalyticsProductsResponse.Product product = new WbAnalyticsProductsResponse.Product();
        product.setNmId(nmId);
        product.setTitle("Analytics Product " + nmId);

        WbAnalyticsProductsResponse.Statistic statistic = new WbAnalyticsProductsResponse.Statistic();
        statistic.setSelected(java.util.Map.of("openCount", 10, "orderCount", 2, "conversions", java.util.Map.of("addToCartPercent", 20)));
        statistic.setPast(java.util.Map.of("openCount", 8, "orderCount", 1, "conversions", java.util.Map.of("addToCartPercent", 10)));
        statistic.setComparison(java.util.Map.of("openCountDynamic", 25, "orderCountDynamic", 100));

        WbAnalyticsProductsResponse.ProductAnalytics analytics = new WbAnalyticsProductsResponse.ProductAnalytics();
        analytics.setProduct(product);
        analytics.setStatistic(statistic);
        return analytics;
    }

    private WbAnalyticsHistoryResponse history(Long nmId, LocalDate date) {
        WbAnalyticsHistoryResponse response = new WbAnalyticsHistoryResponse();
        WbAnalyticsHistoryResponse.Product product = new WbAnalyticsHistoryResponse.Product();
        product.setNmId(nmId);
        product.setTitle("Analytics Product " + nmId);
        response.setProduct(product);
        response.setCurrency("RUB");

        WbAnalyticsHistoryResponse.HistoryPoint point = new WbAnalyticsHistoryResponse.HistoryPoint();
        point.setDate(date.toString());
        point.setOpenCount(10L);
        point.setOrderCount(2L);
        response.setHistory(List.of(point));
        return response;
    }
}
