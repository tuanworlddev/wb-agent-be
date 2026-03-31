package com.tuandev.wb_agent_be.domain.repository;

import com.tuandev.wb_agent_be.domain.entity.SeasonalOpportunityType;
import com.tuandev.wb_agent_be.domain.entity.SeasonalTrendDirection;
import com.tuandev.wb_agent_be.domain.entity.WbSeasonalOpportunityEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;

@Repository
public interface WbSeasonalOpportunityRepository extends JpaRepository<WbSeasonalOpportunityEntity, Long> {

    interface SeasonalSignalProjection {
        Long getCardId();

        Long getNmId();

        String getProductTitle();

        Boolean getCardActive();

        Long getTotalUnits();

        Long getSelectedOpenCount();

        Long getSelectedCartCount();

        Long getSelectedOrderCount();

        Integer getSelectedAddToCartPercent();

        Integer getSelectedCartToOrderPercent();

        Integer getComparisonOpenCountDynamic();

        Integer getComparisonOrderCountDynamic();

        Long getFirstHalfOpenCount();

        Long getLastHalfOpenCount();

        Long getFirstHalfOrderCount();

        Long getLastHalfOrderCount();

        String getAdsCandidateType();

        Integer getAdsScore();

        String getAdsReadinessLevel();

        LocalDate getSelectedStartDate();

        LocalDate getSelectedEndDate();

        String getCurrency();
    }

    @Query("""
            select opportunity
            from WbSeasonalOpportunityEntity opportunity
            where opportunity.shop.shopId = :shopId
              and (:type is null or opportunity.seasonalType = :type)
              and (:minScore is null or opportunity.score >= :minScore)
              and (:trendDirection is null or opportunity.trendDirection = :trendDirection)
              and (:activeOnly is null or opportunity.cardActive = :activeOnly)
            """)
    Page<WbSeasonalOpportunityEntity> findFilteredByShopId(@Param("shopId") Long shopId,
                                                           @Param("type") SeasonalOpportunityType type,
                                                           @Param("minScore") Integer minScore,
                                                           @Param("trendDirection") SeasonalTrendDirection trendDirection,
                                                           @Param("activeOnly") Boolean activeOnly,
                                                           Pageable pageable);

    List<WbSeasonalOpportunityEntity> findAllByShop_ShopId(Long shopId);

    @Query(value = """
            select c.id as cardId,
                   c.nm_id as nmId,
                   coalesce(nullif(c.title, ''), concat('nmId ', c.nm_id)) as productTitle,
                   c.is_active as cardActive,
                   coalesce(stock.total_units, 0) as totalUnits,
                   s.selected_open_count as selectedOpenCount,
                   s.selected_cart_count as selectedCartCount,
                   s.selected_order_count as selectedOrderCount,
                   s.selected_add_to_cart_percent as selectedAddToCartPercent,
                   s.selected_cart_to_order_percent as selectedCartToOrderPercent,
                   s.comparison_open_count_dynamic as comparisonOpenCountDynamic,
                   s.comparison_order_count_dynamic as comparisonOrderCountDynamic,
                   coalesce(history.first_half_open_count, 0) as firstHalfOpenCount,
                   coalesce(history.last_half_open_count, 0) as lastHalfOpenCount,
                   coalesce(history.first_half_order_count, 0) as firstHalfOrderCount,
                   coalesce(history.last_half_order_count, 0) as lastHalfOrderCount,
                   ads.candidate_type as adsCandidateType,
                   ads.score as adsScore,
                   ads.readiness_level as adsReadinessLevel,
                   s.selected_start_date as selectedStartDate,
                   s.selected_end_date as selectedEndDate,
                   s.currency as currency
            from wb_card c
            left join (
                select shop_id, card_id, sum(amount)::bigint as total_units
                from wb_stock_level
                group by shop_id, card_id
            ) stock
                on stock.shop_id = c.shop_id
               and stock.card_id = c.id
            left join wb_analytics_product_snapshot s
                on s.shop_id = c.shop_id
               and s.nm_id = c.nm_id
               and s.selected_start_date = :selectedStartDate
               and s.selected_end_date = :selectedEndDate
            left join (
                select shop_id,
                       nm_id,
                       coalesce(sum(case when bucket_date between :historyStartDate and :historyMidDate then open_count else 0 end), 0)::bigint as first_half_open_count,
                       coalesce(sum(case when bucket_date between :secondHalfStartDate and :historyEndDate then open_count else 0 end), 0)::bigint as last_half_open_count,
                       coalesce(sum(case when bucket_date between :historyStartDate and :historyMidDate then order_count else 0 end), 0)::bigint as first_half_order_count,
                       coalesce(sum(case when bucket_date between :secondHalfStartDate and :historyEndDate then order_count else 0 end), 0)::bigint as last_half_order_count
                from wb_analytics_product_history
                where bucket_date between :historyStartDate and :historyEndDate
                group by shop_id, nm_id
            ) history
                on history.shop_id = c.shop_id
               and history.nm_id = c.nm_id
            left join wb_ads_intelligence ads
                on ads.shop_id = c.shop_id
               and ads.nm_id = c.nm_id
            where c.shop_id = :shopId
            order by c.nm_id asc
            """, nativeQuery = true)
    List<SeasonalSignalProjection> findSeasonalSignalsByShopId(@Param("shopId") Long shopId,
                                                               @Param("selectedStartDate") LocalDate selectedStartDate,
                                                               @Param("selectedEndDate") LocalDate selectedEndDate,
                                                               @Param("historyStartDate") LocalDate historyStartDate,
                                                               @Param("historyMidDate") LocalDate historyMidDate,
                                                               @Param("secondHalfStartDate") LocalDate secondHalfStartDate,
                                                               @Param("historyEndDate") LocalDate historyEndDate);
}
