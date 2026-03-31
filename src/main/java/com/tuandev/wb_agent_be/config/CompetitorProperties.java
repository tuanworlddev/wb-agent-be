package com.tuandev.wb_agent_be.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@ConfigurationProperties(prefix = "competitor")
@Getter
@Setter
public class CompetitorProperties {

    private String catalogBaseUrl = "https://catalog.wb.ru";
    private String searchBaseUrl = "https://search.wb.ru";
    private Duration timeout = Duration.ofSeconds(20);
    private Duration staleAfter = Duration.ofHours(6);
    private Duration requestDelay = Duration.ofMillis(800);
    private int maxTargetsPerRefresh = 3;
}
