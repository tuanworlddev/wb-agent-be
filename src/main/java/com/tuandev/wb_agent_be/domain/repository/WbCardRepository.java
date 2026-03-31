package com.tuandev.wb_agent_be.domain.repository;

import com.tuandev.wb_agent_be.domain.entity.WbCardEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface WbCardRepository extends JpaRepository<WbCardEntity, Long> {
    interface CardSummaryProjection {
        long getTotalCards();

        long getActiveCards();
    }

    Optional<WbCardEntity> findByShop_ShopIdAndNmId(Long shopId, Long nmId);

    Optional<WbCardEntity> findByIdAndShop_ShopId(Long id, Long shopId);

    List<WbCardEntity> findAllByShop_ShopIdAndNmIdIn(Long shopId, Collection<Long> nmIds);

    List<WbCardEntity> findAllByShop_ShopIdOrderByNmIdAsc(Long shopId);

    long countByShop_ShopId(Long shopId);

    @Query("""
            select count(card) as totalCards,
                   coalesce(sum(case when card.isActive = true then 1 else 0 end), 0) as activeCards
            from WbCardEntity card
            where card.shop.shopId = :shopId
            """)
    CardSummaryProjection summarizeByShopId(Long shopId);

    @Modifying
    @Query("""
            update WbCardEntity card
            set card.isActive = false
            where card.shop.shopId = :shopId
              and card.isActive = true
              and (card.syncedAt is null or card.syncedAt < :runStartedAt)
            """)
    int markInactiveForShopBefore(Long shopId, OffsetDateTime runStartedAt);
}
