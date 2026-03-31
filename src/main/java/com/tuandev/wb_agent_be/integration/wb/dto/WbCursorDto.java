package com.tuandev.wb_agent_be.integration.wb.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

@Data
public class WbCursorDto {
    private String updatedAt;
    
    @JsonProperty("nmID")
    private Long nmId;
    
    private Integer total;
}
