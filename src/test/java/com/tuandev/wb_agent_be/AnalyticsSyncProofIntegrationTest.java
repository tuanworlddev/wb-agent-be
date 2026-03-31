package com.tuandev.wb_agent_be;

import com.tuandev.wb_agent_be.domain.entity.AnalyticsAggregationLevel;
import com.tuandev.wb_agent_be.domain.entity.ShopStatus;
import com.tuandev.wb_agent_be.domain.entity.SyncStatus;
import com.tuandev.wb_agent_be.domain.entity.UserRole;
import com.tuandev.wb_agent_be.domain.entity.UserStatus;
import com.tuandev.wb_agent_be.domain.entity.WbAnalyticsProductHistoryEntity;
import com.tuandev.wb_agent_be.domain.entity.WbAnalyticsProductSnapshotEntity;
import com.tuandev.wb_agent_be.domain.entity.WbCardEntity;
import com.tuandev.wb_agent_be.domain.entity.WbShopCredentialsEntity;
import com.tuandev.wb_agent_be.domain.entity.WbShopEntity;
import com.tuandev.wb_agent_be.domain.entity.WbSyncLogEntity;
import com.tuandev.wb_agent_be.domain.entity.WbSyncStateEntity;
import com.tuandev.wb_agent_be.domain.entity.WbUserEntity;
import com.tuandev.wb_agent_be.domain.repository.WbAnalyticsProductHistoryRepository;
import com.tuandev.wb_agent_be.domain.repository.WbAnalyticsProductSnapshotRepository;
import com.tuandev.wb_agent_be.domain.repository.WbCardRepository;
import com.tuandev.wb_agent_be.domain.repository.WbShopCredentialsRepository;
import com.tuandev.wb_agent_be.domain.repository.WbShopRepository;
import com.tuandev.wb_agent_be.domain.repository.WbSyncLogRepository;
import com.tuandev.wb_agent_be.domain.repository.WbSyncStateRepository;
import com.tuandev.wb_agent_be.domain.repository.WbUserRepository;
import com.tuandev.wb_agent_be.integration.wb.client.WbApiClient;
import com.tuandev.wb_agent_be.integration.wb.dto.WbAnalyticsHistoryRequest;
import com.tuandev.wb_agent_be.integration.wb.dto.WbAnalyticsHistoryResponse;
import com.tuandev.wb_agent_be.integration.wb.dto.WbAnalyticsPeriodRequest;
import com.tuandev.wb_agent_be.integration.wb.dto.WbAnalyticsProductsResponse;
import com.tuandev.wb_agent_be.service.AnalyticsSyncService;
import com.tuandev.wb_agent_be.service.WbCredentialsCryptoService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import reactor.core.publisher.Mono;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.when;

@SpringBootTest
class AnalyticsSyncProofIntegrationTest {

    @Autowired
    private AnalyticsSyncService analyticsSyncService;

    @Autowired
    private WbUserRepository userRepository;

    @Autowired
    private WbShopRepository shopRepository;

    @Autowired
    private WbShopCredentialsRepository credentialsRepository;

    @Autowired
    private WbCardRepository cardRepository;

    @Autowired
    private WbAnalyticsProductSnapshotRepository snapshotRepository;

    @Autowired
    private WbAnalyticsProductHistoryRepository historyRepository;

    @Autowired
    private WbSyncStateRepository syncStateRepository;

    @Autowired
    private WbSyncLogRepository syncLogRepository;

    @Autowired
    private WbCredentialsCryptoService cryptoService;

    @MockitoBean
    private WbApiClient wbApiClient;

    @MockitoBean
    private com.tuandev.wb_agent_be.service.ShopSyncLockService syncLockService;

    @MockitoBean
    private com.tuandev.wb_agent_be.service.WbShopRateLimiterService rateLimiterService;

    private Long userId;
    private Long shopId;

    @BeforeEach
    void setUp() {
        reset(wbApiClient, syncLockService, rateLimiterService);
        doNothing().when(rateLimiterService).acquireAnalyticsPermit(any());
        when(syncLockService.acquireAnalyticsSyncLock(any())).thenReturn(Optional.of(UUID.randomUUID().toString()));
        doNothing().when(syncLockService).releaseAnalyticsSyncLock(any(), any());

        WbUserEntity user = userRepository.save(WbUserEntity.builder()
                .email("analytics-proof-" + UUID.randomUUID() + "@test.com")
                .passwordHash("hash")
                .role(UserRole.ROLE_SELLER)
                .status(UserStatus.ACTIVE)
                .build());
        userId = user.getUserId();

        WbShopEntity shop = shopRepository.save(WbShopEntity.builder()
                .user(user)
                .name("Analytics Proof Shop " + UUID.randomUUID())
                .status(ShopStatus.ACTIVE)
                .build());
        shopId = shop.getShopId();

        credentialsRepository.save(WbShopCredentialsEntity.builder()
                .shop(shop)
                .wbApiKeyEncrypted(cryptoService.encrypt("analytics-proof-token"))
                .wbApiKeyMasked(cryptoService.mask("analytics-proof-token"))
                .build());

        cardRepository.save(createCard(shop, 1001L));
        cardRepository.save(createCard(shop, 1002L));
        cardRepository.save(createCard(shop, 1003L));
    }

    @AfterEach
    void tearDown() {
        historyRepository.deleteAll();
        snapshotRepository.deleteAll();
        cardRepository.deleteAll();
        syncLogRepository.deleteAll();
        syncStateRepository.deleteAll();
        credentialsRepository.deleteAll();
        shopRepository.deleteAll();
        userRepository.deleteAll();
    }

    @Test
    void syncTwice_updatesAnalyticsRowsWithoutDuplicates() {
        when(wbApiClient.getSalesFunnelProducts(eq("analytics-proof-token"), any(WbAnalyticsPeriodRequest.class)))
                .thenReturn(Mono.just(periodResponse(List.of(
                        product(1001L, 2L, 20),
                        product(1002L, 3L, 30)
                ), "RUB")))
                .thenReturn(Mono.just(periodResponse(List.of(
                        product(1001L, 7L, 70),
                        product(1002L, 9L, 90)
                ), "RUB")));
        when(wbApiClient.getSalesFunnelProductHistory(eq("analytics-proof-token"), any(WbAnalyticsHistoryRequest.class)))
                .thenReturn(Mono.just(List.of(
                        history(1001L, 2L),
                        history(1002L, 3L)
                )))
                .thenReturn(Mono.just(List.of(
                        history(1001L, 7L),
                        history(1002L, 9L)
                )));

        analyticsSyncService.syncAnalytics(userId, shopId, 10, 30, true);

        List<WbAnalyticsProductSnapshotEntity> firstSnapshots = snapshotRepository.findAllByShop_ShopIdOrderByNmIdAsc(shopId);
        List<WbAnalyticsProductHistoryEntity> firstHistory = historyRepository.findAllByShop_ShopIdOrderByNmIdAscBucketDateAsc(shopId);
        Set<Long> snapshotIds = firstSnapshots.stream().map(WbAnalyticsProductSnapshotEntity::getId).collect(Collectors.toSet());
        Set<Long> historyIds = firstHistory.stream().map(WbAnalyticsProductHistoryEntity::getId).collect(Collectors.toSet());

        analyticsSyncService.syncAnalytics(userId, shopId, 10, 30, true);

        List<WbAnalyticsProductSnapshotEntity> secondSnapshots = snapshotRepository.findAllByShop_ShopIdOrderByNmIdAsc(shopId);
        List<WbAnalyticsProductHistoryEntity> secondHistory = historyRepository.findAllByShop_ShopIdOrderByNmIdAscBucketDateAsc(shopId);

        assertEquals(2, secondSnapshots.size());
        assertEquals(2, secondHistory.size());
        assertEquals(snapshotIds, secondSnapshots.stream().map(WbAnalyticsProductSnapshotEntity::getId).collect(Collectors.toSet()));
        assertEquals(historyIds, secondHistory.stream().map(WbAnalyticsProductHistoryEntity::getId).collect(Collectors.toSet()));
        assertEquals(7L, secondSnapshots.getFirst().getSelectedOrderCount());
        assertEquals(7L, secondHistory.getFirst().getOrderCount());
    }

    @Test
    void interruptedSync_resumesFromCommittedOffset() {
        when(wbApiClient.getSalesFunnelProducts(eq("analytics-proof-token"), any(WbAnalyticsPeriodRequest.class)))
                .thenReturn(Mono.just(periodResponse(List.of(
                        product(1001L, 2L, 20),
                        product(1002L, 3L, 30)
                ), "RUB")))
                .thenReturn(Mono.just(periodResponse(List.of(
                        product(1003L, 4L, 40)
                ), "RUB")))
                .thenReturn(Mono.just(periodResponse(List.of(
                        product(1003L, 4L, 40)
                ), "RUB")));
        when(wbApiClient.getSalesFunnelProductHistory(eq("analytics-proof-token"), any(WbAnalyticsHistoryRequest.class)))
                .thenReturn(Mono.just(List.of(
                        history(1001L, 2L),
                        history(1002L, 3L)
                )))
                .thenThrow(new IllegalStateException("analytics downstream failed"))
                .thenReturn(Mono.just(List.of(history(1003L, 4L))));

        assertThrows(IllegalStateException.class, () -> analyticsSyncService.syncAnalytics(userId, shopId, 2, 30, false));

        WbSyncStateEntity failedState = syncStateRepository.findByShopIdAndSyncName(shopId, "analytics").orElseThrow();
        assertEquals(SyncStatus.FAILED, failedState.getStatus());
        assertEquals(2, failedState.getCursorOffset());
        assertEquals(2, snapshotRepository.countByShop_ShopId(shopId));

        analyticsSyncService.syncAnalytics(userId, shopId, 2, 30, false);

        WbSyncStateEntity resumedState = syncStateRepository.findByShopIdAndSyncName(shopId, "analytics").orElseThrow();
        WbSyncLogEntity lastLog = syncLogRepository.findTopByShop_ShopIdAndSyncNameOrderByStartedAtDesc(shopId, "analytics").orElseThrow();
        List<WbAnalyticsProductSnapshotEntity> snapshots = snapshotRepository.findAllByShop_ShopIdOrderByNmIdAsc(shopId);
        List<WbAnalyticsProductHistoryEntity> history = historyRepository.findAllByShop_ShopIdOrderByNmIdAscBucketDateAsc(shopId);

        assertEquals(SyncStatus.COMPLETED, resumedState.getStatus());
        assertEquals(0, resumedState.getCursorOffset());
        assertEquals(SyncStatus.COMPLETED, lastLog.getStatus());
        assertEquals(3, snapshots.size());
        assertEquals(3, history.size());
        assertTrue(history.stream().allMatch(item -> item.getAggregationLevel() == AnalyticsAggregationLevel.DAY));
    }

    private WbCardEntity createCard(WbShopEntity shop, Long nmId) {
        WbCardEntity card = new WbCardEntity();
        card.setShop(shop);
        card.setNmId(nmId);
        card.setImtId(nmId + 1_000);
        card.setTitle("Card " + nmId);
        card.setIsActive(true);
        return card;
    }

    private WbAnalyticsProductsResponse periodResponse(List<WbAnalyticsProductsResponse.ProductAnalytics> products, String currency) {
        WbAnalyticsProductsResponse response = new WbAnalyticsProductsResponse();
        WbAnalyticsProductsResponse.DataPayload payload = new WbAnalyticsProductsResponse.DataPayload();
        payload.setProducts(products);
        payload.setCurrency(currency);
        response.setData(payload);
        return response;
    }

    private WbAnalyticsProductsResponse.ProductAnalytics product(Long nmId, Long orderCount, int orderDynamic) {
        WbAnalyticsProductsResponse.Product product = new WbAnalyticsProductsResponse.Product();
        product.setNmId(nmId);
        product.setTitle("Analytics Product " + nmId);
        product.setVendorCode("vendor-" + nmId);
        product.setBrandName("Brand");
        product.setSubjectId(10);
        product.setSubjectName("Subject");

        WbAnalyticsProductsResponse.Statistic statistic = new WbAnalyticsProductsResponse.Statistic();
        statistic.setSelected(java.util.Map.of(
                "openCount", 10,
                "cartCount", 5,
                "orderCount", orderCount,
                "orderSum", orderCount * 100,
                "buyoutCount", orderCount,
                "buyoutSum", orderCount * 100,
                "conversions", java.util.Map.of(
                        "addToCartPercent", 50,
                        "cartToOrderPercent", 40,
                        "buyoutPercent", 100
                )
        ));
        statistic.setPast(java.util.Map.of(
                "openCount", 9,
                "cartCount", 4,
                "orderCount", Math.max(orderCount - 1, 0),
                "orderSum", Math.max(orderCount - 1, 0) * 100,
                "buyoutCount", Math.max(orderCount - 1, 0),
                "buyoutSum", Math.max(orderCount - 1, 0) * 100,
                "conversions", java.util.Map.of(
                        "addToCartPercent", 40,
                        "cartToOrderPercent", 30,
                        "buyoutPercent", 90
                )
        ));
        statistic.setComparison(java.util.Map.of(
                "openCountDynamic", 10,
                "cartCountDynamic", 20,
                "orderCountDynamic", orderDynamic,
                "orderSumDynamic", orderDynamic,
                "buyoutCountDynamic", orderDynamic,
                "buyoutSumDynamic", orderDynamic
        ));

        WbAnalyticsProductsResponse.ProductAnalytics analytics = new WbAnalyticsProductsResponse.ProductAnalytics();
        analytics.setProduct(product);
        analytics.setStatistic(statistic);
        return analytics;
    }

    private WbAnalyticsHistoryResponse history(Long nmId, Long orderCount) {
        WbAnalyticsHistoryResponse response = new WbAnalyticsHistoryResponse();
        WbAnalyticsHistoryResponse.Product product = new WbAnalyticsHistoryResponse.Product();
        product.setNmId(nmId);
        product.setTitle("Analytics Product " + nmId);
        product.setVendorCode("vendor-" + nmId);
        product.setBrandName("Brand");
        product.setSubjectId(10);
        product.setSubjectName("Subject");
        response.setProduct(product);
        response.setCurrency("RUB");

        WbAnalyticsHistoryResponse.HistoryPoint point = new WbAnalyticsHistoryResponse.HistoryPoint();
        point.setDate(LocalDate.now().minusDays(1).toString());
        point.setOpenCount(10L);
        point.setCartCount(5L);
        point.setOrderCount(orderCount);
        point.setOrderSum(orderCount * 100);
        point.setBuyoutCount(orderCount);
        point.setBuyoutSum(orderCount * 100);
        point.setBuyoutPercent(100);
        point.setAddToCartConversion(50);
        point.setCartToOrderConversion(40);
        point.setAddToWishlistCount(2L);
        response.setHistory(List.of(point));
        return response;
    }
}
