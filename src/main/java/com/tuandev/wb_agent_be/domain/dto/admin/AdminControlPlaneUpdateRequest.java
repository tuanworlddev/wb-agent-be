package com.tuandev.wb_agent_be.domain.dto.admin;

public record AdminControlPlaneUpdateRequest(
        Object value,
        Boolean enabled
) {
}
