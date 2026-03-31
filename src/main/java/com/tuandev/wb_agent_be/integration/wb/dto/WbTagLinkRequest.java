package com.tuandev.wb_agent_be.integration.wb.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Builder;
import lombok.Value;

import java.util.List;

@Value
@Builder
public class WbTagLinkRequest {
    @JsonProperty("nmID")
    Long nmId;

    @JsonProperty("tagsIDs")
    List<Long> tagIds;
}
