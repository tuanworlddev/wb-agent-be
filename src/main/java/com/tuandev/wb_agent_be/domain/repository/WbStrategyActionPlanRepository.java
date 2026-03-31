package com.tuandev.wb_agent_be.domain.repository;

import com.tuandev.wb_agent_be.domain.entity.WbStrategyActionPlanEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

@Repository
public interface WbStrategyActionPlanRepository extends JpaRepository<WbStrategyActionPlanEntity, Long> {

    List<WbStrategyActionPlanEntity> findAllByStrategy_IdOrderByPositionAsc(Long strategyId);

    List<WbStrategyActionPlanEntity> findAllByStrategy_IdInOrderByStrategy_IdAscPositionAsc(Collection<Long> strategyIds);

    long countByStrategy_Shop_ShopId(Long shopId);
}
