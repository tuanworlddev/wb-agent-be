package com.tuandev.wb_agent_be.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@ConfigurationProperties(prefix = "research.ingestion")
@Getter
@Setter
public class ResearchIngestionProperties {

    private String internalDocumentRoot = "..";
    private Duration timeout = Duration.ofSeconds(20);
    private int chunkSize = 1200;
    private int chunkOverlap = 200;
    private int maxChunksPerDocument = 64;
    private String userAgent = "wb-agent-research-ingestion/1.0";
    private Duration refreshInterval = Duration.ofHours(24);
    private Duration schedulerInitialDelay = Duration.ofMinutes(10);
    private Duration schedulerFixedDelay = Duration.ofMinutes(30);
}
