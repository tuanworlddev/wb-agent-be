package com.tuandev.wb_agent_be.integration.wb.dto;

import org.springframework.core.ParameterizedTypeReference;

import java.util.List;

public record WbWarehouseDto(
        Long id,
        String name,
        Integer officeId,
        Integer cargoType,
        Integer deliveryType,
        Boolean isDeleting,
        Boolean isProcessing
) {
    public static ParameterizedTypeReference<List<WbWarehouseDto>> listTypeReference() {
        return new ParameterizedTypeReference<>() {
        };
    }
}
