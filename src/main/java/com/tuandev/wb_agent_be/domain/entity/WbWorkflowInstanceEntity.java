package com.tuandev.wb_agent_be.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.Setter;

import java.time.OffsetDateTime;

@Entity
@Table(
        name = "wb_workflow_instance",
        uniqueConstraints = {
                @UniqueConstraint(name = "uq_wb_workflow_instance_workflow_id", columnNames = "workflow_id"),
                @UniqueConstraint(name = "uq_wb_workflow_instance_business", columnNames = {"workflow_type", "business_key_type", "business_key_value"})
        },
        indexes = {
                @Index(name = "idx_wb_workflow_instance_status_updated", columnList = "status, updated_at")
        }
)
@Getter
@Setter
public class WbWorkflowInstanceEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(name = "workflow_type", nullable = false, length = 64)
    private WorkflowType workflowType;

    @Enumerated(EnumType.STRING)
    @Column(name = "business_key_type", nullable = false, length = 64)
    private WorkflowBusinessKeyType businessKeyType;

    @Column(name = "business_key_value", nullable = false, length = 255)
    private String businessKeyValue;

    @Column(name = "workflow_id", nullable = false, length = 255)
    private String workflowId;

    @Column(name = "run_id", length = 255)
    private String runId;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 32)
    private WorkflowInstanceStatus status;

    @Column(name = "current_step", length = 128)
    private String currentStep;

    @Column(name = "last_error", columnDefinition = "text")
    private String lastError;

    @Column(name = "started_at", nullable = false)
    private OffsetDateTime startedAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    @Column(name = "completed_at")
    private OffsetDateTime completedAt;
}
