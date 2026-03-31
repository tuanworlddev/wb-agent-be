package com.tuandev.wb_agent_be.domain.repository;

import com.tuandev.wb_agent_be.domain.entity.LearningScopeType;
import com.tuandev.wb_agent_be.domain.entity.WbLearningSummaryEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface WbLearningSummaryRepository extends JpaRepository<WbLearningSummaryEntity, Long> {

    List<WbLearningSummaryEntity> findByShop_ShopId(Long shopId);

    List<WbLearningSummaryEntity> findByShop_ShopIdAndScopeType(Long shopId, LearningScopeType scopeType);

    long countByShop_ShopId(Long shopId);
}
