package com.tuandev.wb_agent_be.integration.wb.dto;

import lombok.Data;
import org.springframework.core.ParameterizedTypeReference;

import java.util.List;

@Data
public class WbAnalyticsHistoryResponse {

    private Product product;
    private List<HistoryPoint> history;
    private String currency;

    @Data
    public static class Product {
        private Long nmId;
        private String title;
        private String vendorCode;
        private String brandName;
        private Integer subjectId;
        private String subjectName;
    }

    @Data
    public static class HistoryPoint {
        private String date;
        private Long openCount;
        private Long cartCount;
        private Long orderCount;
        private Long orderSum;
        private Long buyoutCount;
        private Long buyoutSum;
        private Integer buyoutPercent;
        private Integer addToCartConversion;
        private Integer cartToOrderConversion;
        private Long addToWishlistCount;
    }

    public static ParameterizedTypeReference<List<WbAnalyticsHistoryResponse>> listTypeReference() {
        return new ParameterizedTypeReference<>() {
        };
    }
}
