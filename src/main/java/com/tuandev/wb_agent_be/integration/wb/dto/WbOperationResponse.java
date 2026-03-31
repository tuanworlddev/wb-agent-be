package com.tuandev.wb_agent_be.integration.wb.dto;

import lombok.Data;

@Data
public class WbOperationResponse {

    private Object data;
    private Boolean error;
    private String errorText;
    private Object additionalErrors;
}
