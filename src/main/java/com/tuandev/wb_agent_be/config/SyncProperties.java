package com.tuandev.wb_agent_be.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@ConfigurationProperties(prefix = "sync")
@Getter
@Setter
public class SyncProperties {

    private final Scheduler scheduler = new Scheduler();
    private final Cards cards = new Cards();
    private final Stocks stocks = new Stocks();
    private final Analytics analytics = new Analytics();

    @Getter
    @Setter
    public static class Scheduler {
        private Duration initialDelay = Duration.ofMinutes(2);
        private Duration stuckWindow = Duration.ofHours(2);
    }

    @Getter
    @Setter
    public abstract static class SyncSettings {
        private Duration scheduleDelay;
        private Duration staleAfter;
        private Duration failureBackoff = Duration.ofMinutes(15);
    }

    @Getter
    @Setter
    public static class Cards extends SyncSettings {
        private int defaultLimit = 100;
        private boolean defaultOnePage = false;

        public Cards() {
            setScheduleDelay(Duration.ofMinutes(30));
            setStaleAfter(Duration.ofMinutes(30));
        }
    }

    @Getter
    @Setter
    public static class Stocks extends SyncSettings {
        private Integer defaultSizeLimit;
        private Integer defaultWarehouseLimit;

        public Stocks() {
            setScheduleDelay(Duration.ofMinutes(10));
            setStaleAfter(Duration.ofMinutes(10));
        }
    }

    @Getter
    @Setter
    public static class Analytics extends SyncSettings {
        private int defaultLimit = 100;
        private int defaultPeriodDays = 30;
        private boolean defaultOnePage = false;

        public Analytics() {
            setScheduleDelay(Duration.ofMinutes(75));
            setStaleAfter(Duration.ofMinutes(90));
        }
    }
}
