package com.tuandev.wb_agent_be.integration.wb.dto;

import lombok.Builder;
import lombok.Data;

import java.util.List;

@Data
@Builder
public class WbAnalyticsPeriodRequest {

    private Period selectedPeriod;
    private Period pastPeriod;
    private List<Long> nmIds;
    private Boolean skipDeletedNm;
    private Integer limit;
    private Integer offset;

    @Data
    @Builder
    public static class Period {
        private String start;
        private String end;
    }
}
