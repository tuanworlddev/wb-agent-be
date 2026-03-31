package com.tuandev.wb_agent_be.domain.dto.shop;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;
import lombok.ToString;

@Data
@ToString(exclude = "wbApiKey")
public class ShopRequest {
    @NotBlank
    private String name;

    @NotBlank
    private String wbApiKey;
}
