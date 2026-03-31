package com.tuandev.wb_agent_be.integration.wb.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

import java.util.List;
import java.util.Map;

@Data
public class WbCardDto {

    @JsonProperty("nmID")
    private Long nmId;

    @JsonProperty("imtID")
    private Long imtId;

    @JsonProperty("nmUUID")
    private String nmUuid;

    private Integer subjectID;
    private String subjectName;
    private String vendorCode;
    private String brand;
    private String title;
    private String description;
    
    private WbDimensionsDto dimensions;
    
    // Storing arbitrarily structured data map to persist cleanly
    private List<Map<String, Object>> photos;
    private List<Map<String, Object>> characteristics;
    private List<Map<String, Object>> tags;
    
    private List<WbCardSizeDto> sizes;
    
    private String createdAt;
    private String updatedAt;

    @Data
    public static class WbDimensionsDto {
        private Integer length;
        private Integer width;
        private Integer height;
        private Double weightBrutto;
        private Boolean isValid;
    }
}
