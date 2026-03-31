package com.tuandev.wb_agent_be.domain.repository;

import com.tuandev.wb_agent_be.domain.entity.SeoOpportunityType;
import com.tuandev.wb_agent_be.domain.entity.WbSeoOpportunityEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Repository
public interface WbSeoOpportunityRepository extends JpaRepository<WbSeoOpportunityEntity, Long> {

    interface SeoSignalProjection {
        Long getCardId();

        Long getNmId();

        String getProductTitle();

        Boolean getCardActive();

        Integer getTitleLength();

        Integer getDescriptionLength();

        String getPhotosJson();

        String getCharacteristicsJson();

        Long getTotalUnits();

        Long getSelectedOpenCount();

        Long getSelectedCartCount();

        Long getSelectedOrderCount();

        Integer getSelectedAddToCartPercent();

        Integer getSelectedCartToOrderPercent();

        Integer getComparisonOpenCountDynamic();

        LocalDate getSelectedStartDate();

        LocalDate getSelectedEndDate();

        String getCurrency();
    }

    @Query("""
            select opportunity
            from WbSeoOpportunityEntity opportunity
            where opportunity.shop.shopId = :shopId
              and (:opportunityType is null or opportunity.opportunityType = :opportunityType)
              and (:minScore is null or opportunity.score >= :minScore)
              and (:activeOnly is null or opportunity.cardActive = :activeOnly)
            """)
    Page<WbSeoOpportunityEntity> findFilteredByShopId(@Param("shopId") Long shopId,
                                                      @Param("opportunityType") SeoOpportunityType opportunityType,
                                                      @Param("minScore") Integer minScore,
                                                      @Param("activeOnly") Boolean activeOnly,
                                                      Pageable pageable);

    List<WbSeoOpportunityEntity> findAllByShop_ShopId(Long shopId);

    Optional<WbSeoOpportunityEntity> findByShop_ShopIdAndNmIdAndOpportunityType(Long shopId, Long nmId, SeoOpportunityType opportunityType);

    @Query(value = """
            select c.id as cardId,
                   c.nm_id as nmId,
                   coalesce(nullif(c.title, ''), nullif(s.title, ''), concat('nmId ', c.nm_id)) as productTitle,
                   c.is_active as cardActive,
                   char_length(coalesce(c.title, '')) as titleLength,
                   char_length(coalesce(c.description, '')) as descriptionLength,
                   cast(c.photos as varchar) as photosJson,
                   cast(c.characteristics as varchar) as characteristicsJson,
                   coalesce(stock.total_units, 0) as totalUnits,
                   s.selected_open_count as selectedOpenCount,
                   s.selected_cart_count as selectedCartCount,
                   s.selected_order_count as selectedOrderCount,
                   s.selected_add_to_cart_percent as selectedAddToCartPercent,
                   s.selected_cart_to_order_percent as selectedCartToOrderPercent,
                   s.comparison_open_count_dynamic as comparisonOpenCountDynamic,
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
            where c.shop_id = :shopId
            order by c.nm_id asc
            """, nativeQuery = true)
    List<SeoSignalProjection> findSeoSignalsByShopId(@Param("shopId") Long shopId,
                                                     @Param("selectedStartDate") LocalDate selectedStartDate,
                                                     @Param("selectedEndDate") LocalDate selectedEndDate);
}
