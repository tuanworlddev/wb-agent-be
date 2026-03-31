package com.tuandev.wb_agent_be.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@ConfigurationProperties(prefix = "workflows.temporal")
@Getter
@Setter
public class TemporalWorkflowProperties {

    private boolean enabled = true;
    private String target = "localhost:7233";
    private String namespace = "default";
    private String bootstrapTaskQueue = "wb-shop-bootstrap";
    private String monitoringTaskQueue = "wb-monitoring-cycle";
    private String researchRefreshTaskQueue = "wb-research-refresh";
    private String outcomeReevaluationTaskQueue = "wb-outcome-reevaluation";
    private boolean workerAutoStart = true;
    private Duration workflowRunTimeout = Duration.ofMinutes(30);
    private Duration activityStartToCloseTimeout = Duration.ofMinutes(10);
    private int activityMaxAttempts = 5;
    private Duration activityInitialRetryInterval = Duration.ofSeconds(5);
    private Duration activityMaximumRetryInterval = Duration.ofMinutes(2);
}
