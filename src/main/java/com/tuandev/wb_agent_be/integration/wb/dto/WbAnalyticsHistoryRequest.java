package com.tuandev.wb_agent_be.integration.wb.dto;

import lombok.Builder;
import lombok.Data;

import java.util.List;

@Data
@Builder
public class WbAnalyticsHistoryRequest {

    private Period selectedPeriod;
    private List<Long> nmIds;
    private Boolean skipDeletedNm;
    private String aggregationLevel;

    @Data
    @Builder
    public static class Period {
        private String start;
        private String end;
    }
}
