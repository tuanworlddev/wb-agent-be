package com.tuandev.wb_agent_be.domain.repository;

import com.tuandev.wb_agent_be.domain.entity.SkuProblemSeverity;
import com.tuandev.wb_agent_be.domain.entity.SkuProblemStatus;
import com.tuandev.wb_agent_be.domain.entity.SkuProblemType;
import com.tuandev.wb_agent_be.domain.entity.WbSkuProblemEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface WbSkuProblemRepository extends JpaRepository<WbSkuProblemEntity, Long> {

    interface CountBySeverityProjection {
        SkuProblemSeverity getSeverity();

        long getTotal();
    }

    interface CountByTypeProjection {
        SkuProblemType getProblemType();

        long getTotal();
    }

    Optional<WbSkuProblemEntity> findByIdAndShop_ShopId(Long id, Long shopId);

    Optional<WbSkuProblemEntity> findByShop_ShopIdAndNmIdAndProblemType(Long shopId, Long nmId, SkuProblemType problemType);

    List<WbSkuProblemEntity> findAllByShop_ShopId(Long shopId);

    @Query("""
            select problem
            from WbSkuProblemEntity problem
            where problem.shop.shopId = :shopId
              and (:problemType is null or problem.problemType = :problemType)
              and (:severity is null or problem.severity = :severity)
              and (:status is null or problem.status = :status)
              and (:nmId is null or problem.nmId = :nmId)
            """)
    Page<WbSkuProblemEntity> findFilteredByShopId(Long shopId,
                                                  SkuProblemType problemType,
                                                  SkuProblemSeverity severity,
                                                  SkuProblemStatus status,
                                                  Long nmId,
                                                  Pageable pageable);

    long countByShop_ShopIdAndStatus(Long shopId, SkuProblemStatus status);

    @Query("""
            select problem.severity as severity, count(problem) as total
            from WbSkuProblemEntity problem
            where problem.shop.shopId = :shopId
              and problem.status = :status
            group by problem.severity
            """)
    List<CountBySeverityProjection> countBySeverity(Long shopId, SkuProblemStatus status);

    @Query("""
            select problem.problemType as problemType, count(problem) as total
            from WbSkuProblemEntity problem
            where problem.shop.shopId = :shopId
              and problem.status = :status
            group by problem.problemType
            """)
    List<CountByTypeProjection> countByType(Long shopId, SkuProblemStatus status);

    List<WbSkuProblemEntity> findTop5ByShop_ShopIdAndStatusOrderByScoreDescUpdatedAtDesc(Long shopId, SkuProblemStatus status);
}
