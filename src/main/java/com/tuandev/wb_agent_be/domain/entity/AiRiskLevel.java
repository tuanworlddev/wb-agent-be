package com.tuandev.wb_agent_be.domain.entity;

import com.fasterxml.jackson.annotation.JsonCreator;

public enum AiRiskLevel {
    LOW,
    MEDIUM,
    HIGH;

    @JsonCreator
    public static AiRiskLevel fromValue(String value) {
        return value == null ? null : AiRiskLevel.valueOf(value.trim().toUpperCase());
    }
}
