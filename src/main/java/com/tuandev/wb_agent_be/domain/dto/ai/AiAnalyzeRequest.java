package com.tuandev.wb_agent_be.domain.dto.ai;

import com.tuandev.wb_agent_be.domain.entity.AiAnalysisIntent;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

import java.util.Map;

@Getter
@Setter
public class AiAnalyzeRequest {

    @NotNull
    private AiAnalysisIntent intent;

    @Min(1)
    @Max(90)
    private Integer windowDays = 30;

    @Min(1)
    @Max(25)
    private Integer limit = 10;

    private Map<String, Object> filters;
}
