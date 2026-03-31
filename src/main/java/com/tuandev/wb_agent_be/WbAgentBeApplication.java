package com.tuandev.wb_agent_be;

import com.tuandev.wb_agent_be.config.CompetitorProperties;
import com.tuandev.wb_agent_be.config.MonitoringProperties;
import com.tuandev.wb_agent_be.config.ResearchIngestionProperties;
import com.tuandev.wb_agent_be.config.SyncProperties;
import com.tuandev.wb_agent_be.config.TemporalWorkflowProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableAsync
@EnableScheduling
@EnableConfigurationProperties({SyncProperties.class, CompetitorProperties.class, MonitoringProperties.class, ResearchIngestionProperties.class, TemporalWorkflowProperties.class})
public class WbAgentBeApplication {

	public static void main(String[] args) {
		SpringApplication.run(WbAgentBeApplication.class, args);
	}

}
