package com.tuandev.wb_agent_be.domain.repository;

import com.tuandev.wb_agent_be.domain.entity.AdsCandidateType;
import com.tuandev.wb_agent_be.domain.entity.WbAdsIntelligenceEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;

@Repository
public interface WbAdsIntelligenceRepository extends JpaRepository<WbAdsIntelligenceEntity, Long> {

    interface AdsSignalProjection {
        Long getCardId();

        Long getNmId();

        String getProductTitle();

        Boolean getCardActive();

        Long getTotalUnits();

        Long getSelectedOpenCount();

        Long getSelectedCartCount();

        Long getSelectedOrderCount();

        Long getSelectedBuyoutCount();

        Integer getSelectedAddToCartPercent();

        Integer getSelectedCartToOrderPercent();

        Integer getSelectedBuyoutPercent();

        Integer getComparisonOpenCountDynamic();

        Integer getComparisonOrderCountDynamic();

        Long getRecentOpenCount();

        Long getRecentOrderCount();

        Integer getSeoMaxScore();

        Integer getSeoWeakListingScore();

        Integer getSeoLowMediaScore();

        Integer getSeoHighTrafficLowConversionScore();

        LocalDate getSelectedStartDate();

        LocalDate getSelectedEndDate();

        String getCurrency();
    }

    @Query("""
            select intelligence
            from WbAdsIntelligenceEntity intelligence
            where intelligence.shop.shopId = :shopId
              and (:candidateType is null or intelligence.candidateType = :candidateType)
              and (:minScore is null or intelligence.score >= :minScore)
              and (:activeOnly is null or intelligence.cardActive = :activeOnly)
            """)
    Page<WbAdsIntelligenceEntity> findFilteredByShopId(@Param("shopId") Long shopId,
                                                       @Param("candidateType") AdsCandidateType candidateType,
                                                       @Param("minScore") Integer minScore,
                                                       @Param("activeOnly") Boolean activeOnly,
                                                       Pageable pageable);

    List<WbAdsIntelligenceEntity> findAllByShop_ShopId(Long shopId);

    @Query(value = """
            select c.id as cardId,
                   c.nm_id as nmId,
                   coalesce(nullif(c.title, ''), concat('nmId ', c.nm_id)) as productTitle,
                   c.is_active as cardActive,
                   coalesce(stock.total_units, 0) as totalUnits,
                   s.selected_open_count as selectedOpenCount,
                   s.selected_cart_count as selectedCartCount,
                   s.selected_order_count as selectedOrderCount,
                   s.selected_buyout_count as selectedBuyoutCount,
                   s.selected_add_to_cart_percent as selectedAddToCartPercent,
                   s.selected_cart_to_order_percent as selectedCartToOrderPercent,
                   s.selected_buyout_percent as selectedBuyoutPercent,
                   s.comparison_open_count_dynamic as comparisonOpenCountDynamic,
                   s.comparison_order_count_dynamic as comparisonOrderCountDynamic,
                   coalesce(history.recent_open_count, 0) as recentOpenCount,
                   coalesce(history.recent_order_count, 0) as recentOrderCount,
                   coalesce(seo.max_score, 0) as seoMaxScore,
                   coalesce(seo.weak_listing_score, 0) as seoWeakListingScore,
                   coalesce(seo.low_media_score, 0) as seoLowMediaScore,
                   coalesce(seo.high_traffic_low_conversion_score, 0) as seoHighTrafficLowConversionScore,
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
                       coalesce(sum(open_count), 0)::bigint as recent_open_count,
                       coalesce(sum(order_count), 0)::bigint as recent_order_count
                from wb_analytics_product_history
                where bucket_date between :historyStartDate and :historyEndDate
                group by shop_id, nm_id
            ) history
                on history.shop_id = c.shop_id
               and history.nm_id = c.nm_id
            left join (
                select shop_id,
                       nm_id,
                       coalesce(max(score), 0) as max_score,
                       coalesce(max(case when opportunity_type = 'WEAK_LISTING_METADATA' then score else 0 end), 0) as weak_listing_score,
                       coalesce(max(case when opportunity_type = 'LOW_MEDIA_RICHNESS' then score else 0 end), 0) as low_media_score,
                       coalesce(max(case when opportunity_type = 'HIGH_TRAFFIC_LOW_CONVERSION' then score else 0 end), 0) as high_traffic_low_conversion_score
                from wb_seo_opportunity
                group by shop_id, nm_id
            ) seo
                on seo.shop_id = c.shop_id
               and seo.nm_id = c.nm_id
            where c.shop_id = :shopId
            order by c.nm_id asc
            """, nativeQuery = true)
    List<AdsSignalProjection> findAdsSignalsByShopId(@Param("shopId") Long shopId,
                                                     @Param("selectedStartDate") LocalDate selectedStartDate,
                                                     @Param("selectedEndDate") LocalDate selectedEndDate,
                                                     @Param("historyStartDate") LocalDate historyStartDate,
                                                     @Param("historyEndDate") LocalDate historyEndDate);
}
