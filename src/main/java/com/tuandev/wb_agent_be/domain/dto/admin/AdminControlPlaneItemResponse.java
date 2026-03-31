package com.tuandev.wb_agent_be.domain.dto.admin;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.tuandev.wb_agent_be.domain.entity.ControlPlaneConfigGroup;
import com.tuandev.wb_agent_be.domain.entity.ControlPlaneConfigKey;
import com.tuandev.wb_agent_be.domain.entity.ControlPlaneScope;
import com.tuandev.wb_agent_be.domain.entity.ControlPlaneValueType;

public record AdminControlPlaneItemResponse(
        Long id,
        @JsonProperty("config_group") ControlPlaneConfigGroup configGroup,
        @JsonProperty("config_key") ControlPlaneConfigKey configKey,
        @JsonProperty("value_type") ControlPlaneValueType valueType,
        ControlPlaneScope scope,
        boolean enabled,
        Object value,
        String description,
        @JsonProperty("runtime_integrated") boolean runtimeIntegrated,
        @JsonProperty("using_default") boolean usingDefault,
        @JsonProperty("updated_by") Long updatedBy,
        @JsonProperty("updated_at") String updatedAt
) {
}
