package com.tuandev.wb_agent_be;

import com.tuandev.wb_agent_be.domain.dto.inventory.InventoryRiskListResponse;
import com.tuandev.wb_agent_be.domain.dto.inventory.InventoryRiskSort;
import com.tuandev.wb_agent_be.domain.entity.InventoryRiskType;
import com.tuandev.wb_agent_be.domain.entity.ShopStatus;
import com.tuandev.wb_agent_be.domain.entity.WbShopEntity;
import com.tuandev.wb_agent_be.domain.repository.WbStockLevelRepository;
import com.tuandev.wb_agent_be.service.InventoryRiskService;
import com.tuandev.wb_agent_be.service.ControlPlaneService;
import com.tuandev.wb_agent_be.service.ShopService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class InventoryRiskServiceTest {

    @Mock
    private ShopService shopService;

    @Mock
    private WbStockLevelRepository stockLevelRepository;
    @Mock
    private ControlPlaneService controlPlaneService;

    private InventoryRiskService inventoryRiskService;

    @BeforeEach
    void setUp() {
        inventoryRiskService = new InventoryRiskService(shopService, stockLevelRepository, controlPlaneService);
        when(controlPlaneService.inventoryLowStockThreshold(InventoryRiskService.LOW_STOCK_THRESHOLD))
                .thenReturn(InventoryRiskService.LOW_STOCK_THRESHOLD);
    }

    @Test
    void listRisks_classifiesAndSortsOperationalRiskRows() {
        WbShopEntity shop = WbShopEntity.builder()
                .shopId(15L)
                .name("Risk Shop")
                .status(ShopStatus.ACTIVE)
                .build();

        when(shopService.getOwnedShopOrThrow(4L, 15L)).thenReturn(shop);
        when(stockLevelRepository.findInventoryRiskSignalsByShopId(15L, InventoryRiskService.LOW_STOCK_THRESHOLD))
                .thenReturn(List.of(
                        signal(3001L, "Zero coat", true, 2L, 0L, 2L, 0L, "2026-03-29T08:00:00Z"),
                        signal(3002L, "Gap coat", true, 3L, 12L, 1L, 0L, "2026-03-29T08:05:00Z"),
                        signal(3003L, "Low coat", true, 2L, 4L, 0L, 2L, "2026-03-29T08:10:00Z"),
                        signal(3004L, "Healthy coat", true, 2L, 25L, 0L, 0L, "2026-03-29T08:10:00Z")
                ));

        InventoryRiskListResponse response = inventoryRiskService.listRisks(4L, 15L, null, true, InventoryRiskSort.SCORE_DESC, 0, 10);

        assertEquals(3, response.items().size());
        assertEquals(InventoryRiskType.OUT_OF_STOCK, response.items().get(0).riskType());
        assertEquals(InventoryRiskType.SIZE_GAP, response.items().get(1).riskType());
        assertEquals(InventoryRiskType.LOW_STOCK, response.items().get(2).riskType());
        assertEquals("Zero coat", response.items().get(0).productTitle());
        assertEquals(3, response.totalElements());
    }

    @Test
    void listRisks_filtersAndPaginatesInMemoryFromAggregatedSignals() {
        WbShopEntity shop = WbShopEntity.builder()
                .shopId(16L)
                .name("Risk Shop")
                .status(ShopStatus.ACTIVE)
                .build();

        when(shopService.getOwnedShopOrThrow(4L, 16L)).thenReturn(shop);
        when(stockLevelRepository.findInventoryRiskSignalsByShopId(16L, InventoryRiskService.LOW_STOCK_THRESHOLD))
                .thenReturn(List.of(
                        signal(4001L, "Gap coat", true, 3L, 12L, 1L, 0L, "2026-03-29T08:05:00Z"),
                        signal(4002L, "Low coat A", true, 2L, 4L, 0L, 2L, "2026-03-29T08:10:00Z"),
                        signal(4003L, "Low coat B", false, 2L, 3L, 0L, 1L, "2026-03-29T08:11:00Z")
                ));

        InventoryRiskListResponse response = inventoryRiskService.listRisks(
                4L,
                16L,
                InventoryRiskType.LOW_STOCK,
                true,
                InventoryRiskSort.UPDATED_DESC,
                0,
                1
        );

        assertEquals(1, response.items().size());
        assertEquals("Low coat A", response.items().getFirst().productTitle());
        assertEquals(1, response.totalElements());
        assertEquals(1, response.totalPages());
    }

    private WbStockLevelRepository.InventoryRiskSignalProjection signal(Long nmId,
                                                                        String productTitle,
                                                                        boolean cardActive,
                                                                        Long trackedSizes,
                                                                        Long totalUnits,
                                                                        Long zeroStockSizes,
                                                                        Long lowStockSizes,
                                                                        String lastSyncedAt) {
        return new WbStockLevelRepository.InventoryRiskSignalProjection() {
            @Override
            public Long getCardId() {
                return nmId + 1000;
            }

            @Override
            public Long getNmId() {
                return nmId;
            }

            @Override
            public String getProductTitle() {
                return productTitle;
            }

            @Override
            public Boolean getCardActive() {
                return cardActive;
            }

            @Override
            public Long getTrackedSizes() {
                return trackedSizes;
            }

            @Override
            public Long getTotalUnits() {
                return totalUnits;
            }

            @Override
            public Long getZeroStockSizes() {
                return zeroStockSizes;
            }

            @Override
            public Long getLowStockSizes() {
                return lowStockSizes;
            }

            @Override
            public Instant getLastSyncedAt() {
                return Instant.parse(lastSyncedAt);
            }
        };
    }
}
