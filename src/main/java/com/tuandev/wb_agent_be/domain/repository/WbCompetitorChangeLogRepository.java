package com.tuandev.wb_agent_be.domain.repository;

import com.tuandev.wb_agent_be.domain.entity.WbCompetitorChangeLogEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.List;

@Repository
public interface WbCompetitorChangeLogRepository extends JpaRepository<WbCompetitorChangeLogEntity, Long> {

    long countByShop_ShopIdAndObservedAtAfter(Long shopId, OffsetDateTime observedAt);

    List<WbCompetitorChangeLogEntity> findTop10ByShop_ShopIdAndObservedAtAfterOrderByObservedAtDesc(Long shopId, OffsetDateTime observedAt);

    List<WbCompetitorChangeLogEntity> findAllByShop_ShopIdOrderByObservedAtDesc(Long shopId);
}
