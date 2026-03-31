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
import lombok.Getter;
import lombok.Setter;

import java.time.OffsetDateTime;

@Entity
@Table(
        name = "wb_control_plane_audit_log",
        indexes = {
                @Index(name = "idx_wb_control_plane_audit_key_updated", columnList = "config_key, updated_at")
        }
)
@Getter
@Setter
public class WbControlPlaneAuditLogEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(name = "config_group", nullable = false, length = 64)
    private ControlPlaneConfigGroup configGroup;

    @Enumerated(EnumType.STRING)
    @Column(name = "config_key", nullable = false, length = 128)
    private ControlPlaneConfigKey configKey;

    @Enumerated(EnumType.STRING)
    @Column(name = "scope", nullable = false, length = 32)
    private ControlPlaneScope scope;

    @Column(name = "before_enabled")
    private Boolean beforeEnabled;

    @Column(name = "after_enabled")
    private Boolean afterEnabled;

    @Column(name = "before_value_json", columnDefinition = "text")
    private String beforeValueJson;

    @Column(name = "after_value_json", columnDefinition = "text")
    private String afterValueJson;

    @Column(name = "updated_by_user_id", nullable = false)
    private Long updatedByUserId;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;
}
