package com.tuandev.wb_agent_be.integration.wb.dto;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.util.List;

@Data
@AllArgsConstructor
public class WbStockRequest {
    private List<Long> chrtIds;
}
