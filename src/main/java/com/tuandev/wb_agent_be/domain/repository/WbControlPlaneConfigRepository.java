package com.tuandev.wb_agent_be.domain.repository;

import com.tuandev.wb_agent_be.domain.entity.ControlPlaneConfigGroup;
import com.tuandev.wb_agent_be.domain.entity.ControlPlaneConfigKey;
import com.tuandev.wb_agent_be.domain.entity.ControlPlaneScope;
import com.tuandev.wb_agent_be.domain.entity.WbControlPlaneConfigEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface WbControlPlaneConfigRepository extends JpaRepository<WbControlPlaneConfigEntity, Long> {

    Optional<WbControlPlaneConfigEntity> findByScopeAndConfigKey(ControlPlaneScope scope, ControlPlaneConfigKey configKey);

    List<WbControlPlaneConfigEntity> findAllByConfigGroupOrderByConfigKeyAsc(ControlPlaneConfigGroup configGroup);
}
