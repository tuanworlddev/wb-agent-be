package com.tuandev.wb_agent_be.integration.wb.dto;

import lombok.Data;

import java.util.List;

@Data
public class WbTagListResponse {

    private List<WbTagDto> data;
    private Boolean error;
    private String errorText;
    private Object additionalErrors;
}
