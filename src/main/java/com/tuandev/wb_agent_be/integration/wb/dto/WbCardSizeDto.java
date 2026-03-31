package com.tuandev.wb_agent_be.integration.wb.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

import java.util.List;

@Data
public class WbCardSizeDto {
    @JsonProperty("chrtID")
    private Long chrtId;
    private String techSize;
    private String wbSize;
    private List<String> skus;
}
