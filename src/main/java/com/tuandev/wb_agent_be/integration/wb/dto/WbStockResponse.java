package com.tuandev.wb_agent_be.integration.wb.dto;

import lombok.Data;

import java.util.List;

@Data
public class WbStockResponse {
    private List<WbStockDto> stocks;
}
