package com.tuandev.wb_agent_be.domain.repository;

import com.tuandev.wb_agent_be.domain.entity.StrategyStatus;
import com.tuandev.wb_agent_be.domain.entity.WbStrategyEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface WbStrategyRepository extends JpaRepository<WbStrategyEntity, Long> {

    List<WbStrategyEntity> findAllByShop_ShopId(Long shopId);

    List<WbStrategyEntity> findAllByShop_ShopIdAndStatusOrderByPriorityScoreDescCreatedAtDesc(Long shopId, StrategyStatus status);

    List<WbStrategyEntity> findAllByShop_ShopIdAndStatus(Long shopId, StrategyStatus status);

    Optional<WbStrategyEntity> findByIdAndShop_ShopId(Long id, Long shopId);

    long countByShop_ShopId(Long shopId);

    long countByShop_ShopIdAndStatus(Long shopId, StrategyStatus status);
}
