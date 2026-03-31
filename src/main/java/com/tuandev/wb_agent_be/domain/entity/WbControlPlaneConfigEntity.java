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
        name = "wb_control_plane_config",
        indexes = {
                @Index(name = "uq_wb_control_plane_config_key", columnList = "scope, config_key", unique = true),
                @Index(name = "idx_wb_control_plane_config_group_updated", columnList = "config_group, updated_at")
        }
)
@Getter
@Setter
public class WbControlPlaneConfigEntity {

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
    @Column(name = "value_type", nullable = false, length = 32)
    private ControlPlaneValueType valueType;

    @Enumerated(EnumType.STRING)
    @Column(name = "scope", nullable = false, length = 32)
    private ControlPlaneScope scope;

    @Column(name = "enabled", nullable = false)
    private Boolean enabled;

    @Column(name = "string_value", length = 512)
    private String stringValue;

    @Column(name = "number_value")
    private Long numberValue;

    @Column(name = "boolean_value")
    private Boolean booleanValue;

    @Column(name = "json_value", columnDefinition = "text")
    private String jsonValue;

    @Column(name = "updated_by_user_id")
    private Long updatedByUserId;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;
}
