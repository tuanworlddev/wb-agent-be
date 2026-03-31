package com.tuandev.wb_agent_be.domain.repository;

import com.tuandev.wb_agent_be.domain.entity.ResearchIngestionStatus;
import com.tuandev.wb_agent_be.domain.entity.ResearchSourceType;
import com.tuandev.wb_agent_be.domain.entity.WbResearchSourceEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface WbResearchSourceRepository extends JpaRepository<WbResearchSourceEntity, Long> {
    Optional<WbResearchSourceEntity> findBySourceTypeAndSourceReference(ResearchSourceType sourceType, String sourceReference);

    List<WbResearchSourceEntity> findAllByOrderByUpdatedAtDesc();

    List<WbResearchSourceEntity> findAllByEnabledOrderByUpdatedAtDesc(Boolean enabled);

    List<WbResearchSourceEntity> findAllBySourceTypeOrderByUpdatedAtDesc(ResearchSourceType sourceType);

    List<WbResearchSourceEntity> findAllByIngestionStatusOrderByUpdatedAtDesc(ResearchIngestionStatus ingestionStatus);
}
