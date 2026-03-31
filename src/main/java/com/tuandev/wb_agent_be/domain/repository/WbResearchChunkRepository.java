package com.tuandev.wb_agent_be.domain.repository;

import com.tuandev.wb_agent_be.domain.entity.ResearchSourceType;
import com.tuandev.wb_agent_be.domain.entity.WbResearchChunkEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

@Repository
public interface WbResearchChunkRepository extends JpaRepository<WbResearchChunkEntity, Long> {
    long countBySource_Id(Long sourceId);

    void deleteAllBySource_Id(Long sourceId);

    @Query("""
            select chunk
            from WbResearchChunkEntity chunk
            join chunk.source source
            where source.enabled = true
              and source.sourceType in :sourceTypes
            order by source.updatedAt desc, chunk.chunkIndex asc
            """)
    List<WbResearchChunkEntity> findCandidateChunks(@Param("sourceTypes") Collection<ResearchSourceType> sourceTypes,
                                                    Pageable pageable);
}
