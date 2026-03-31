package com.tuandev.wb_agent_be.domain.repository;

import com.tuandev.wb_agent_be.domain.entity.WbCompetitorSnapshotEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface WbCompetitorSnapshotRepository extends JpaRepository<WbCompetitorSnapshotEntity, Long> {
    List<WbCompetitorSnapshotEntity> findAllByShop_ShopId(Long shopId);

    Optional<WbCompetitorSnapshotEntity> findByCompetitorTarget_Id(Long competitorTargetId);

    long countByShop_ShopId(Long shopId);

    long countByShop_ShopIdAndObservedAtBefore(Long shopId, OffsetDateTime cutoff);

    void deleteByCompetitorTarget_Id(Long competitorTargetId);
}
