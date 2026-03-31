package com.tuandev.wb_agent_be.domain.repository;

import com.tuandev.wb_agent_be.domain.entity.WbSyncStateEntity;
import com.tuandev.wb_agent_be.domain.entity.WbSyncStateId;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface WbSyncStateRepository extends JpaRepository<WbSyncStateEntity, WbSyncStateId> {
    Optional<WbSyncStateEntity> findByShopIdAndSyncName(Long shopId, String syncName);

    List<WbSyncStateEntity> findAllByShopId(Long shopId);

    List<WbSyncStateEntity> findAllBySyncNameAndNextScheduledAtLessThanEqual(String syncName, OffsetDateTime nextScheduledAt);
}
