package com.tuandev.wb_agent_be.domain.repository;

import com.tuandev.wb_agent_be.domain.entity.WbWorkflowInstanceEntity;
import com.tuandev.wb_agent_be.domain.entity.WorkflowBusinessKeyType;
import com.tuandev.wb_agent_be.domain.entity.WorkflowType;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface WbWorkflowInstanceRepository extends JpaRepository<WbWorkflowInstanceEntity, Long> {

    Optional<WbWorkflowInstanceEntity> findByWorkflowId(String workflowId);

    Optional<WbWorkflowInstanceEntity> findByWorkflowTypeAndBusinessKeyTypeAndBusinessKeyValue(
            WorkflowType workflowType,
            WorkflowBusinessKeyType businessKeyType,
            String businessKeyValue
    );
}
