package com.tuandev.wb_agent_be.integration.wb.dto;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class WbCardListRequest {
    private Settings settings;

    @Data
    @Builder
    public static class Settings {
        private Sort sort;
        private Cursor cursor;
        private Filter filter;
    }

    @Data
    @Builder
    public static class Sort {
        private Boolean ascending;
    }

    @Data
    @Builder
    public static class Cursor {
        private Integer limit;
        private String updatedAt;
        private Long nmID;
    }

    @Data
    @Builder
    public static class Filter {
        private Integer withPhoto;
        private String textSearch;
    }
}
