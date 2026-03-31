package com.tuandev.wb_agent_be.domain.repository;

import com.tuandev.wb_agent_be.domain.entity.AiAnalysisIntent;
import com.tuandev.wb_agent_be.domain.entity.AiRiskLevel;
import com.tuandev.wb_agent_be.domain.entity.RecommendationPriority;
import com.tuandev.wb_agent_be.domain.entity.RecommendationSourceType;
import com.tuandev.wb_agent_be.domain.entity.RecommendationStatus;
import com.tuandev.wb_agent_be.domain.entity.SkuProblemType;
import com.tuandev.wb_agent_be.domain.entity.WbRecommendationEntity;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface WbRecommendationRepository extends JpaRepository<WbRecommendationEntity, Long> {
    interface RecommendationPriorityCountProjection {
        RecommendationPriority getPriority();

        long getTotal();
    }

    interface RecommendationIntentCountProjection {
        AiAnalysisIntent getIntent();

        long getTotal();
    }

    interface RecommendationHighlightProjection {
        Long getId();

        AiAnalysisIntent getIntent();

        RecommendationPriority getPriority();

        AiRiskLevel getRiskLevel();

        String getTitle();

        String getSummary();

        String getReason();

        String getSuggestedAction();

        OffsetDateTime getCreatedAt();
    }

    List<WbRecommendationEntity> findByShop_ShopId(Long shopId);

    Optional<WbRecommendationEntity> findByIdAndShop_ShopId(Long id, Long shopId);

    Optional<WbRecommendationEntity> findFirstByShop_ShopIdAndDedupeKeyAndStatusInOrderByCreatedAtAsc(
            Long shopId,
            String dedupeKey,
            List<RecommendationStatus> statuses
    );

    Optional<WbRecommendationEntity> findFirstByShop_ShopIdAndDedupeKeyAndStatusInOrderByCreatedAtDesc(
            Long shopId,
            String dedupeKey,
            List<RecommendationStatus> statuses
    );

    Optional<WbRecommendationEntity> findFirstByShop_ShopIdAndDedupeKeyOrderByCreatedAtDesc(Long shopId, String dedupeKey);

    long countByShop_ShopId(Long shopId);

    long countByShop_ShopIdAndStatus(Long shopId, RecommendationStatus status);

    long countByShop_ShopIdAndStatusAndPriority(Long shopId, RecommendationStatus status, RecommendationPriority priority);

    @Query("""
            select recommendation.priority as priority, count(recommendation) as total
            from WbRecommendationEntity recommendation
            where recommendation.shop.shopId = :shopId
              and recommendation.status = :status
            group by recommendation.priority
            """)
    List<RecommendationPriorityCountProjection> summarizeOpenByPriority(Long shopId, RecommendationStatus status);

    @Query("""
            select recommendation.intent as intent, count(recommendation) as total
            from WbRecommendationEntity recommendation
            where recommendation.shop.shopId = :shopId
              and recommendation.status = :status
            group by recommendation.intent
            """)
    List<RecommendationIntentCountProjection> summarizeOpenByIntent(Long shopId, RecommendationStatus status);

    @Query("""
            select recommendation
            from WbRecommendationEntity recommendation
            where recommendation.shop.shopId = :shopId
              and (:status is null or recommendation.status = :status)
              and (:priority is null or recommendation.priority = :priority)
              and (:intent is null or recommendation.intent = :intent)
              and (:createdFrom is null or recommendation.createdAt >= :createdFrom)
              and (:createdTo is null or recommendation.createdAt <= :createdTo)
              and (:problemType is null or recommendation.problemType = :problemType)
              and (:nmId is null or recommendation.nmId = :nmId)
              and (:sourceType is null or recommendation.sourceType = :sourceType)
            """)
    List<WbRecommendationEntity> findFilteredByShopId(Long shopId,
                                                      RecommendationStatus status,
                                                      RecommendationPriority priority,
                                                      AiAnalysisIntent intent,
                                                      OffsetDateTime createdFrom,
                                                      OffsetDateTime createdTo,
                                                      SkuProblemType problemType,
                                                      Long nmId,
                                                      RecommendationSourceType sourceType);

    @Query("""
            select recommendation.id as id,
                   recommendation.intent as intent,
                   recommendation.priority as priority,
                   recommendation.riskLevel as riskLevel,
                   recommendation.title as title,
                   recommendation.summary as summary,
                   recommendation.reason as reason,
                   recommendation.suggestedAction as suggestedAction,
                   recommendation.createdAt as createdAt
            from WbRecommendationEntity recommendation
            where recommendation.shop.shopId = :shopId
              and recommendation.status = :status
            order by case recommendation.priority
                        when com.tuandev.wb_agent_be.domain.entity.RecommendationPriority.CRITICAL then 4
                        when com.tuandev.wb_agent_be.domain.entity.RecommendationPriority.HIGH then 3
                        when com.tuandev.wb_agent_be.domain.entity.RecommendationPriority.MEDIUM then 2
                        else 1
                     end desc,
                     recommendation.createdAt desc
            """)
    List<RecommendationHighlightProjection> findTopHighlightsByShopIdAndStatus(Long shopId, RecommendationStatus status, Pageable pageable);
}
