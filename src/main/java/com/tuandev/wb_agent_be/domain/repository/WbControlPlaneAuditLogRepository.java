package com.tuandev.wb_agent_be.domain.repository;

import com.tuandev.wb_agent_be.domain.entity.WbControlPlaneAuditLogEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface WbControlPlaneAuditLogRepository extends JpaRepository<WbControlPlaneAuditLogEntity, Long> {
}
