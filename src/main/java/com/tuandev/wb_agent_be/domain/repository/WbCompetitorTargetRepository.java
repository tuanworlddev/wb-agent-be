package com.tuandev.wb_agent_be.domain.repository;

import com.tuandev.wb_agent_be.domain.entity.WbCompetitorTargetEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface WbCompetitorTargetRepository extends JpaRepository<WbCompetitorTargetEntity, Long> {
    List<WbCompetitorTargetEntity> findAllByShop_ShopIdOrderByUpdatedAtDesc(Long shopId);

    List<WbCompetitorTargetEntity> findAllByShop_ShopIdAndIsActiveTrueOrderByUpdatedAtDesc(Long shopId);

    Optional<WbCompetitorTargetEntity> findByIdAndShop_ShopId(Long id, Long shopId);

    Optional<WbCompetitorTargetEntity> findByShop_ShopIdAndSellerCard_IdAndCompetitorNmId(Long shopId, Long sellerCardId, Long competitorNmId);

    long countByShop_ShopIdAndIsActiveTrue(Long shopId);
}
