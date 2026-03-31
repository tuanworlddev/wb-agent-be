package com.tuandev.wb_agent_be.domain.dto.copilot;

import com.tuandev.wb_agent_be.domain.entity.AiAnalysisIntent;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class CopilotAskRequest {

    @NotBlank
    @Size(max = 500)
    private String question;

    private AiAnalysisIntent intent;

    private Long problemId;

    private Long recommendationId;

    private Long actionPlanId;

    private Long nmId;

    @Min(1)
    @Max(10)
    private Integer limit = 5;
}
