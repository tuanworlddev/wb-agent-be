package com.tuandev.wb_agent_be.domain.repository;

import com.tuandev.wb_agent_be.domain.entity.CompetitorPricePosition;
import com.tuandev.wb_agent_be.domain.entity.CompetitorStrength;
import com.tuandev.wb_agent_be.domain.entity.WbCompetitorInsightEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.time.Instant;
import java.util.List;

@Repository
public interface WbCompetitorInsightRepository extends JpaRepository<WbCompetitorInsightEntity, Long> {

    interface CompetitorSignalProjection {
        Long getCardId();

        Long getNmId();

        String getProductTitle();

        Boolean getCardActive();

        Integer getSellerTitleLength();

        Integer getSellerDescriptionLength();

        Integer getSellerPhotoCount();

        Integer getSellerCharacteristicCount();

        Double getSellerObservedPrice();

        Double getSellerProductRating();

        Long getSelectedOpenCount();

        Long getTotalUnits();

        Integer getSeoMaxScore();

        Integer getAdsScore();

        Integer getCompetitorCount();

        Double getCompetitorMedianPrice();

        Double getCompetitorAvgRating();

        Double getCompetitorAvgReviewCount();

        Double getCompetitorAvgImageCount();

        Double getCompetitorAvgAttributeRichness();

        Instant getLatestObservedAt();
    }

    @Query("""
            select insight
            from WbCompetitorInsightEntity insight
            where insight.shop.shopId = :shopId
              and (:minScore is null or insight.score >= :minScore)
              and (:pricePosition is null or insight.pricePosition = :pricePosition)
              and (:contentStrength is null or insight.contentStrength = :contentStrength)
            """)
    Page<WbCompetitorInsightEntity> findFilteredByShopId(@Param("shopId") Long shopId,
                                                         @Param("minScore") Integer minScore,
                                                         @Param("pricePosition") CompetitorPricePosition pricePosition,
                                                         @Param("contentStrength") CompetitorStrength contentStrength,
                                                         Pageable pageable);

    List<WbCompetitorInsightEntity> findAllByShop_ShopId(Long shopId);

    @Query(value = """
            select c.id as cardId,
                   c.nm_id as nmId,
                   coalesce(nullif(c.title, ''), concat('nmId ', c.nm_id)) as productTitle,
                   c.is_active as cardActive,
                   char_length(coalesce(c.title, '')) as sellerTitleLength,
                   char_length(coalesce(c.description, '')) as sellerDescriptionLength,
                   jsonb_array_length(coalesce(c.photos, '[]'::jsonb)) as sellerPhotoCount,
                   jsonb_array_length(coalesce(c.characteristics, '[]'::jsonb)) as sellerCharacteristicCount,
                   case
                       when coalesce(s.selected_order_count, 0) > 0 then round((s.selected_order_sum::numeric / s.selected_order_count::numeric) / 100.0, 2)
                       when coalesce(s.past_order_count, 0) > 0 then round((s.past_order_sum::numeric / s.past_order_count::numeric) / 100.0, 2)
                       else null
                   end::double precision as sellerObservedPrice,
                   s.product_rating as sellerProductRating,
                   coalesce(s.selected_open_count, 0)::bigint as selectedOpenCount,
                   coalesce(stock.total_units, 0)::bigint as totalUnits,
                   coalesce(seo.max_score, 0) as seoMaxScore,
                   coalesce(ads.score, 0) as adsScore,
                   competitor.competitor_count as competitorCount,
                   competitor.competitor_median_price as competitorMedianPrice,
                   competitor.competitor_avg_rating as competitorAvgRating,
                   competitor.competitor_avg_review_count as competitorAvgReviewCount,
                   competitor.competitor_avg_image_count as competitorAvgImageCount,
                   competitor.competitor_avg_attribute_richness as competitorAvgAttributeRichness,
                   competitor.latest_observed_at as latestObservedAt
            from (
                select t.shop_id,
                       t.seller_card_id,
                       t.seller_nm_id,
                       count(cs.id)::integer as competitor_count,
                       percentile_cont(0.5) within group (order by cs.price) as competitor_median_price,
                       avg(cs.rating)::double precision as competitor_avg_rating,
                       avg(cs.review_count)::double precision as competitor_avg_review_count,
                       avg(cs.image_count)::double precision as competitor_avg_image_count,
                       avg(cs.attribute_richness)::double precision as competitor_avg_attribute_richness,
                       max(cs.observed_at) as latest_observed_at
                from wb_competitor_target t
                join wb_competitor_snapshot cs
                    on cs.competitor_target_id = t.id
                where t.shop_id = :shopId
                  and t.is_active = true
                group by t.shop_id, t.seller_card_id, t.seller_nm_id
            ) competitor
            join wb_card c
                on c.shop_id = competitor.shop_id
               and c.id = competitor.seller_card_id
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
                select shop_id, nm_id, coalesce(max(score), 0) as max_score
                from wb_seo_opportunity
                group by shop_id, nm_id
            ) seo
                on seo.shop_id = c.shop_id
               and seo.nm_id = c.nm_id
            left join wb_ads_intelligence ads
                on ads.shop_id = c.shop_id
               and ads.nm_id = c.nm_id
            order by c.nm_id asc
            """, nativeQuery = true)
    List<CompetitorSignalProjection> findCompetitorSignalsByShopId(@Param("shopId") Long shopId,
                                                                   @Param("selectedStartDate") LocalDate selectedStartDate,
                                                                   @Param("selectedEndDate") LocalDate selectedEndDate);
}
