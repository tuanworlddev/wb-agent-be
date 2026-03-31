package com.tuandev.wb_agent_be.integration.wb.dto;

import lombok.Data;

import java.util.List;

@Data
public class WbCardListResponse {
    private List<WbCardDto> cards;
    private WbCursorDto cursor;
}
