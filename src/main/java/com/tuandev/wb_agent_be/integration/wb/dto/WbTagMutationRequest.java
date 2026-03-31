package com.tuandev.wb_agent_be.integration.wb.dto;

import lombok.Builder;
import lombok.Value;

@Value
@Builder
public class WbTagMutationRequest {
    String color;
    String name;
}
