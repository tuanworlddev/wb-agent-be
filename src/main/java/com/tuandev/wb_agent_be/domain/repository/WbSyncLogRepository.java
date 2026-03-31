package com.tuandev.wb_agent_be.domain.repository;

import com.tuandev.wb_agent_be.domain.entity.WbSyncLogEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface WbSyncLogRepository extends JpaRepository<WbSyncLogEntity, Long> {
    Optional<WbSyncLogEntity> findTopByShop_ShopIdAndSyncNameOrderByStartedAtDesc(Long shopId, String syncName);
}
