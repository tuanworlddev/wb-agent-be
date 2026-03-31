package com.tuandev.wb_agent_be.domain.repository;

import com.tuandev.wb_agent_be.domain.entity.WbStockLevelEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface WbStockLevelRepository extends JpaRepository<WbStockLevelEntity, Long> {
    interface InventorySummaryProjection {
        long getTotalTrackedSizes();

        long getTotalUnits();

        long getZeroStockCount();

        long getLowStockCount();
    }

    interface InventoryRiskSignalProjection {
        Long getCardId();

        Long getNmId();

        String getProductTitle();

        Boolean getCardActive();

        Long getTrackedSizes();

        Long getTotalUnits();

        Long getZeroStockSizes();

        Long getLowStockSizes();

        Object getLastSyncedAt();
    }

    Optional<WbStockLevelEntity> findByShop_ShopIdAndWarehouse_IdAndCardSize_Id(Long shopId, Long warehouseId, Long cardSizeId);

    List<WbStockLevelEntity> findAllByShop_ShopIdOrderByWarehouse_WbWarehouseIdAscCardSize_ChrtIdAsc(Long shopId);

    long countByShop_ShopId(Long shopId);

    @Query(value = """
            select count(*) as totalTrackedSizes,
                   coalesce(sum(aggregated.total_amount), 0) as totalUnits,
                   coalesce(sum(case when aggregated.total_amount = 0 then 1 else 0 end), 0) as zeroStockCount,
                   coalesce(sum(case when aggregated.total_amount > 0 and aggregated.total_amount <= :lowStockThreshold then 1 else 0 end), 0) as lowStockCount
            from (
                select card_size_id, sum(amount) as total_amount
                from wb_stock_level
                where shop_id = :shopId
                group by card_size_id
            ) aggregated
            """, nativeQuery = true)
    InventorySummaryProjection summarizeInventoryByShopId(Long shopId, int lowStockThreshold);

    @Query(value = """
            select c.id as cardId,
                   c.nm_id as nmId,
                   coalesce(nullif(c.title, ''), concat('nmId ', c.nm_id)) as productTitle,
                   c.is_active as cardActive,
                   count(aggregated.card_size_id) as trackedSizes,
                   coalesce(sum(aggregated.total_amount), 0) as totalUnits,
                   coalesce(sum(case when aggregated.total_amount = 0 then 1 else 0 end), 0) as zeroStockSizes,
                   coalesce(sum(case when aggregated.total_amount > 0 and aggregated.total_amount <= :lowStockThreshold then 1 else 0 end), 0) as lowStockSizes,
                   max(aggregated.last_synced_at) as lastSyncedAt
            from wb_card c
            join (
                select card_id,
                       card_size_id,
                       sum(amount)::bigint as total_amount,
                       max(synced_at) as last_synced_at
                from wb_stock_level
                where shop_id = :shopId
                group by card_id, card_size_id
            ) aggregated
                on aggregated.card_id = c.id
            where c.shop_id = :shopId
            group by c.id, c.nm_id, c.title, c.is_active
            order by c.nm_id asc
            """, nativeQuery = true)
    List<InventoryRiskSignalProjection> findInventoryRiskSignalsByShopId(@Param("shopId") Long shopId,
                                                                         @Param("lowStockThreshold") int lowStockThreshold);

    @Modifying
    @Query("""
            update WbStockLevelEntity stock
            set stock.amount = 0,
                stock.syncedAt = :completedAt
            where stock.shop.shopId = :shopId
              and (stock.syncedAt is null or stock.syncedAt < :runStartedAt)
            """)
    int zeroMissingForShopBefore(Long shopId, OffsetDateTime runStartedAt, OffsetDateTime completedAt);
}
