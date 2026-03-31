package com.tuandev.wb_agent_be.domain.repository;

import com.tuandev.wb_agent_be.domain.entity.WbAnalyticsProductSnapshotEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface WbAnalyticsProductSnapshotRepository extends JpaRepository<WbAnalyticsProductSnapshotEntity, Long> {
    interface AnalyticsWindowSummaryProjection {
        Long getProductCount();

        Long getOpenCount();

        Long getCartCount();

        Long getOrderCount();

        Long getBuyoutCount();

        Double getAddToCartPercent();

        Double getCartToOrderPercent();

        Double getBuyoutPercent();
    }

    List<WbAnalyticsProductSnapshotEntity> findAllByShop_ShopIdAndNmIdInAndSelectedStartDateAndSelectedEndDateAndPastStartDateAndPastEndDate(
            Long shopId,
            Collection<Long> nmIds,
            LocalDate selectedStartDate,
            LocalDate selectedEndDate,
            LocalDate pastStartDate,
            LocalDate pastEndDate
    );

    List<WbAnalyticsProductSnapshotEntity> findAllByShop_ShopIdOrderByNmIdAsc(Long shopId);

    long countByShop_ShopId(Long shopId);

    Optional<WbAnalyticsProductSnapshotEntity> findTopByShop_ShopIdOrderBySelectedEndDateDescIdDesc(Long shopId);

    long countByShop_ShopIdAndSelectedStartDateAndSelectedEndDate(Long shopId, LocalDate selectedStartDate, LocalDate selectedEndDate);

    @Query("""
            select count(snapshot) as productCount,
                   coalesce(sum(snapshot.selectedOpenCount), 0) as openCount,
                   coalesce(sum(snapshot.selectedCartCount), 0) as cartCount,
                   coalesce(sum(snapshot.selectedOrderCount), 0) as orderCount,
                   coalesce(sum(snapshot.selectedBuyoutCount), 0) as buyoutCount,
                   avg(snapshot.selectedAddToCartPercent) as addToCartPercent,
                   avg(snapshot.selectedCartToOrderPercent) as cartToOrderPercent,
                   avg(snapshot.selectedBuyoutPercent) as buyoutPercent
            from WbAnalyticsProductSnapshotEntity snapshot
            where snapshot.shop.shopId = :shopId
              and snapshot.selectedStartDate = :selectedStartDate
              and snapshot.selectedEndDate = :selectedEndDate
            """)
    AnalyticsWindowSummaryProjection summarizeSelectedWindowByShopId(Long shopId,
                                                                     LocalDate selectedStartDate,
                                                                     LocalDate selectedEndDate);
}
