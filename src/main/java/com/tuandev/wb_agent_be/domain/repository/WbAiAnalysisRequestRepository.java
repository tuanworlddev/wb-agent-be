package com.tuandev.wb_agent_be.domain.repository;

import com.tuandev.wb_agent_be.domain.entity.AiAnalysisStatus;
import com.tuandev.wb_agent_be.domain.entity.WbAiAnalysisRequestEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

@Repository
public interface WbAiAnalysisRequestRepository extends JpaRepository<WbAiAnalysisRequestEntity, Long> {
    long countByShop_ShopId(Long shopId);

    long countByShop_ShopIdAndStatus(Long shopId, AiAnalysisStatus status);

    @Query("""
            select count(request)
            from WbAiAnalysisRequestEntity request
            where request.shop.shopId = :shopId
              and request.status = com.tuandev.wb_agent_be.domain.entity.AiAnalysisStatus.COMPLETED
            """)
    long countByShop_ShopIdAndStatusCompleted(Long shopId);
}
