package com.tuandev.wb_agent_be.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@ConfigurationProperties(prefix = "monitoring")
@Getter
@Setter
public class MonitoringProperties {

    private Scheduler scheduler = new Scheduler();
    private Duration cooldown = Duration.ofMinutes(30);
    private Duration duplicateActionWindow = Duration.ofMinutes(15);
    private Duration competitorChangeWindow = Duration.ofHours(6);
    private String lockPrefix = "wb";

    @Getter
    @Setter
    public static class Scheduler {
        private Duration initialDelay = Duration.ofMinutes(3);
        private Duration fixedDelay = Duration.ofMinutes(5);
        private Duration failureBackoff = Duration.ofMinutes(5);
    }
}
