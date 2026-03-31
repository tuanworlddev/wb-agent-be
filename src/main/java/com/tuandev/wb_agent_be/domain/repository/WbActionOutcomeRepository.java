package com.tuandev.wb_agent_be.domain.repository;

import com.tuandev.wb_agent_be.domain.entity.ActionOutcomeEvaluationResult;
import com.tuandev.wb_agent_be.domain.entity.ActionType;
import com.tuandev.wb_agent_be.domain.entity.WbActionOutcomeEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface WbActionOutcomeRepository extends JpaRepository<WbActionOutcomeEntity, Long> {

    Optional<WbActionOutcomeEntity> findByActionPlan_Id(Long actionPlanId);

    Optional<WbActionOutcomeEntity> findByIdAndShop_ShopId(Long id, Long shopId);

    @Query("""
            select outcome
            from WbActionOutcomeEntity outcome
            join fetch outcome.actionPlan actionPlan
            join fetch outcome.shop shop
            where outcome.id = :id
            """)
    Optional<WbActionOutcomeEntity> findByIdWithActionPlanAndShop(@Param("id") Long id);

    List<WbActionOutcomeEntity> findByShop_ShopId(Long shopId);

    @Query("""
            select outcome
            from WbActionOutcomeEntity outcome
            join fetch outcome.actionPlan actionPlan
            where outcome.shop.shopId = :shopId
            """)
    List<WbActionOutcomeEntity> findAllByShopIdWithActionPlan(@Param("shopId") Long shopId);

    long countByShop_ShopId(Long shopId);

    long countByShop_ShopIdAndEvaluationResult(Long shopId, ActionOutcomeEvaluationResult evaluationResult);

    long countByShop_ShopIdAndActionType(Long shopId, ActionType actionType);
}
