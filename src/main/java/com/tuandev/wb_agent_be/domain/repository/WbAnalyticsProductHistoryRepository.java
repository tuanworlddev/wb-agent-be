package com.tuandev.wb_agent_be.domain.repository;

import com.tuandev.wb_agent_be.domain.entity.AnalyticsAggregationLevel;
import com.tuandev.wb_agent_be.domain.entity.WbAnalyticsProductHistoryEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

@Repository
public interface WbAnalyticsProductHistoryRepository extends JpaRepository<WbAnalyticsProductHistoryEntity, Long> {
    List<WbAnalyticsProductHistoryEntity> findAllByShop_ShopIdAndNmIdInAndAggregationLevelAndBucketDateBetween(
            Long shopId,
            Collection<Long> nmIds,
            AnalyticsAggregationLevel aggregationLevel,
            LocalDate bucketDateStart,
            LocalDate bucketDateEnd
    );

    List<WbAnalyticsProductHistoryEntity> findAllByShop_ShopIdAndNmIdInAndAggregationLevelAndBucketDateIn(
            Long shopId,
            Collection<Long> nmIds,
            AnalyticsAggregationLevel aggregationLevel,
            Collection<LocalDate> bucketDates
    );

    List<WbAnalyticsProductHistoryEntity> findAllByShop_ShopIdOrderByNmIdAscBucketDateAsc(Long shopId);

    long countByShop_ShopId(Long shopId);

    @org.springframework.data.jpa.repository.Query("""
            select count(distinct history.nmId)
            from WbAnalyticsProductHistoryEntity history
            where history.shop.shopId = :shopId
              and history.bucketDate between :bucketDateStart and :bucketDateEnd
            """)
    long countDistinctNmIdByShopIdAndBucketDateBetween(Long shopId, LocalDate bucketDateStart, LocalDate bucketDateEnd);
}
