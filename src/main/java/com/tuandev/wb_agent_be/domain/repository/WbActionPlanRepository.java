package com.tuandev.wb_agent_be.domain.repository;

import com.tuandev.wb_agent_be.domain.entity.WbActionPlanEntity;
import com.tuandev.wb_agent_be.domain.entity.ActionPlanStatus;
import com.tuandev.wb_agent_be.domain.entity.ActionType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface WbActionPlanRepository extends JpaRepository<WbActionPlanEntity, Long> {

    List<WbActionPlanEntity> findByShop_ShopId(Long shopId);

    Optional<WbActionPlanEntity> findByIdAndShop_ShopId(Long id, Long shopId);

    long countByShop_ShopId(Long shopId);

    List<WbActionPlanEntity> findAllByShop_ShopIdAndActionTypeAndCreatedAtAfterOrderByCreatedAtDesc(
            Long shopId,
            ActionType actionType,
            OffsetDateTime createdAt
    );

    List<WbActionPlanEntity> findAllByShop_ShopIdAndStatusInAndCreatedAtAfterOrderByCreatedAtDesc(
            Long shopId,
            List<ActionPlanStatus> statuses,
            OffsetDateTime createdAt
    );
}
