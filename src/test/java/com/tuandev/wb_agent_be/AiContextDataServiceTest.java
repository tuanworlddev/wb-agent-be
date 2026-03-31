package com.tuandev.wb_agent_be;

import com.tuandev.wb_agent_be.domain.entity.AiAnalysisIntent;
import com.tuandev.wb_agent_be.domain.entity.WbAnalyticsProductHistoryEntity;
import com.tuandev.wb_agent_be.domain.entity.WbAnalyticsProductSnapshotEntity;
import com.tuandev.wb_agent_be.domain.entity.WbCardEntity;
import com.tuandev.wb_agent_be.domain.entity.WbCardSizeEntity;
import com.tuandev.wb_agent_be.domain.entity.WbShopEntity;
import com.tuandev.wb_agent_be.domain.entity.WbStockLevelEntity;
import com.tuandev.wb_agent_be.domain.entity.WbWarehouseEntity;
import com.tuandev.wb_agent_be.domain.repository.WbAnalyticsProductHistoryRepository;
import com.tuandev.wb_agent_be.domain.repository.WbAnalyticsProductSnapshotRepository;
import com.tuandev.wb_agent_be.domain.repository.WbCardRepository;
import com.tuandev.wb_agent_be.domain.repository.WbStockLevelRepository;
import com.tuandev.wb_agent_be.service.AiContextDataService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AiContextDataServiceTest {

    @Mock
    private WbCardRepository cardRepository;

    @Mock
    private WbStockLevelRepository stockLevelRepository;

    @Mock
    private WbAnalyticsProductSnapshotRepository snapshotRepository;

    @Mock
    private WbAnalyticsProductHistoryRepository historyRepository;

    @InjectMocks
    private AiContextDataService aiContextDataService;

    private List<WbCardEntity> cards;
    private List<WbStockLevelEntity> stockLevels;
    private List<WbAnalyticsProductSnapshotEntity> snapshots;
    private List<WbAnalyticsProductHistoryEntity> historyRows;

    @BeforeEach
    void setUp() {
        WbShopEntity shop = new WbShopEntity();
        shop.setShopId(55L);

        WbWarehouseEntity warehouse = new WbWarehouseEntity();
        warehouse.setId(9L);
        warehouse.setShop(shop);

        WbCardEntity adWinner = card(shop, 1001L, "Ad Winner", "Jackets");
        WbCardEntity lowStock = card(shop, 1002L, "Low Stock Hero", "Jeans");
        WbCardEntity slowMover = card(shop, 1003L, "Slow Mover", "Shoes");
        WbCardEntity seasonal = card(shop, 1004L, "Seasonal Spike", "Coats");
        cards = List.of(adWinner, lowStock, slowMover, seasonal);

        stockLevels = List.of(
                stock(shop, warehouse, adWinner, 2001L, 30),
                stock(shop, warehouse, lowStock, 2002L, 2),
                stock(shop, warehouse, slowMover, 2003L, 40),
                stock(shop, warehouse, seasonal, 2004L, 18)
        );

        snapshots = List.of(
                snapshot(shop, adWinner, 8L, 24, 30),
                snapshot(shop, lowStock, 5L, 15, -5),
                snapshot(shop, slowMover, 0L, 3, -30),
                snapshot(shop, seasonal, 4L, 18, 45)
        );

        historyRows = List.of(
                history(shop, adWinner, LocalDate.of(2026, 3, 26), 2L, 20L),
                history(shop, adWinner, LocalDate.of(2026, 3, 28), 5L, 35L),
                history(shop, lowStock, LocalDate.of(2026, 3, 26), 3L, 12L),
                history(shop, lowStock, LocalDate.of(2026, 3, 28), 2L, 10L),
                history(shop, slowMover, LocalDate.of(2026, 3, 26), 1L, 5L),
                history(shop, slowMover, LocalDate.of(2026, 3, 28), 0L, 2L),
                history(shop, seasonal, LocalDate.of(2026, 3, 26), 1L, 8L),
                history(shop, seasonal, LocalDate.of(2026, 3, 28), 6L, 22L)
        );

        when(cardRepository.findAllByShop_ShopIdOrderByNmIdAsc(55L)).thenReturn(cards);
        when(stockLevelRepository.findAllByShop_ShopIdOrderByWarehouse_WbWarehouseIdAscCardSize_ChrtIdAsc(55L)).thenReturn(stockLevels);
        when(snapshotRepository.findAllByShop_ShopIdOrderByNmIdAsc(55L)).thenReturn(snapshots);
        when(historyRepository.findAllByShop_ShopIdOrderByNmIdAscBucketDateAsc(55L)).thenReturn(historyRows);
    }

    @Test
    void buildContext_inventoryHealthPrioritizesLowStockDemand() {
        Map<String, Object> context = aiContextDataService.buildContext(55L, AiAnalysisIntent.INVENTORY_HEALTH, 7, 5, Map.of());
        assertEquals(1002L, firstNmId(context));
    }

    @Test
    void buildContext_slowMoversPrioritizesHighStockLowVelocity() {
        Map<String, Object> context = aiContextDataService.buildContext(55L, AiAnalysisIntent.SLOW_MOVERS, 7, 5, Map.of());
        assertEquals(1003L, firstNmId(context));
    }

    @Test
    void buildContext_adCandidatesPrioritizesHealthyStockAndConversion() {
        Map<String, Object> context = aiContextDataService.buildContext(55L, AiAnalysisIntent.AD_CANDIDATES, 7, 5, Map.of());
        assertEquals(1001L, firstNmId(context));
    }

    @Test
    void buildContext_seasonalOpportunitiesPrioritizesPositiveMomentum() {
        Map<String, Object> context = aiContextDataService.buildContext(55L, AiAnalysisIntent.SEASONAL_OPPORTUNITIES, 7, 5, Map.of());
        assertEquals(1004L, firstNmId(context));
    }

    @SuppressWarnings("unchecked")
    private Long firstNmId(Map<String, Object> context) {
        List<Map<String, Object>> products = (List<Map<String, Object>>) context.get("products");
        return ((Number) products.getFirst().get("nmId")).longValue();
    }

    private WbCardEntity card(WbShopEntity shop, Long nmId, String title, String subjectName) {
        WbCardEntity card = new WbCardEntity();
        card.setId(nmId);
        card.setShop(shop);
        card.setNmId(nmId);
        card.setImtId(nmId + 5000);
        card.setTitle(title);
        card.setSubjectName(subjectName);
        card.setIsActive(true);
        return card;
    }

    private WbStockLevelEntity stock(WbShopEntity shop, WbWarehouseEntity warehouse, WbCardEntity card, Long chrtId, int amount) {
        WbCardSizeEntity size = new WbCardSizeEntity();
        size.setId(chrtId);
        size.setCard(card);
        size.setChrtId(chrtId);

        WbStockLevelEntity stock = new WbStockLevelEntity();
        stock.setShop(shop);
        stock.setWarehouse(warehouse);
        stock.setCard(card);
        stock.setCardSize(size);
        stock.setChrtId(chrtId);
        stock.setAmount(amount);
        stock.setSyncedAt(OffsetDateTime.now());
        return stock;
    }

    private WbAnalyticsProductSnapshotEntity snapshot(WbShopEntity shop,
                                                      WbCardEntity card,
                                                      long selectedOrders,
                                                      int cartToOrderPercent,
                                                      int orderDynamic) {
        WbAnalyticsProductSnapshotEntity snapshot = new WbAnalyticsProductSnapshotEntity();
        snapshot.setShop(shop);
        snapshot.setCard(card);
        snapshot.setNmId(card.getNmId());
        snapshot.setTitle(card.getTitle());
        snapshot.setSelectedStartDate(LocalDate.of(2026, 3, 1));
        snapshot.setSelectedEndDate(LocalDate.of(2026, 3, 28));
        snapshot.setSelectedOpenCount(selectedOrders * 10);
        snapshot.setSelectedOrderCount(selectedOrders);
        snapshot.setSelectedOrderSum(selectedOrders * 100);
        snapshot.setSelectedCartToOrderPercent(cartToOrderPercent);
        snapshot.setComparisonOrderCountDynamic(orderDynamic);
        snapshot.setSyncedAt(OffsetDateTime.now());
        snapshot.setCurrency("RUB");
        return snapshot;
    }

    private WbAnalyticsProductHistoryEntity history(WbShopEntity shop, WbCardEntity card, LocalDate date, long orders, long opens) {
        WbAnalyticsProductHistoryEntity history = new WbAnalyticsProductHistoryEntity();
        history.setShop(shop);
        history.setCard(card);
        history.setNmId(card.getNmId());
        history.setBucketDate(date);
        history.setOrderCount(orders);
        history.setOpenCount(opens);
        history.setCartToOrderConversion(orders > 0 ? 20 : 5);
        history.setAddToCartConversion(orders > 0 ? 30 : 10);
        history.setOrderSum(orders * 100);
        history.setSyncedAt(OffsetDateTime.now());
        return history;
    }
}
