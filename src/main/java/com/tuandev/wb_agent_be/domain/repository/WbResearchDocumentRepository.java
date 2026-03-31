package com.tuandev.wb_agent_be.domain.repository;

import com.tuandev.wb_agent_be.domain.entity.WbResearchDocumentEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface WbResearchDocumentRepository extends JpaRepository<WbResearchDocumentEntity, Long> {
    Optional<WbResearchDocumentEntity> findBySource_Id(Long sourceId);
}
