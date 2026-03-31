package com.tuandev.wb_agent_be.integration.wb.dto;

import lombok.Data;

import java.util.List;
import java.util.Map;

@Data
public class WbAnalyticsProductsResponse {

    private DataPayload data;

    @Data
    public static class DataPayload {
        private List<ProductAnalytics> products;
        private String currency;
    }

    @Data
    public static class ProductAnalytics {
        private Product product;
        private Statistic statistic;
    }

    @Data
    public static class Product {
        private Long nmId;
        private String title;
        private String vendorCode;
        private String brandName;
        private Integer subjectId;
        private String subjectName;
        private List<Map<String, Object>> tags;
        private Double productRating;
        private Double feedbackRating;
        private Stocks stocks;
    }

    @Data
    public static class Stocks {
        private Integer wb;
        private Integer mp;
        private Long balanceSum;
    }

    @Data
    public static class Statistic {
        private Map<String, Object> selected;
        private Map<String, Object> past;
        private Map<String, Object> comparison;
    }
}
