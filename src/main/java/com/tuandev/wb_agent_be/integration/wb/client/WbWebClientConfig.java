package com.tuandev.wb_agent_be.integration.wb.client;

import io.netty.channel.ChannelOption;
import io.netty.handler.timeout.ReadTimeoutHandler;
import io.netty.handler.timeout.WriteTimeoutHandler;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.client.reactive.ReactorClientHttpConnector;
import org.springframework.web.reactive.function.client.ExchangeFilterFunction;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;
import reactor.netty.http.client.HttpClient;

import java.time.Duration;

@Configuration
@Slf4j
public class WbWebClientConfig {

    @Value("${wb.api.base-url}")
    private String contentBaseUrl;

    @Value("${wb.api.marketplace-base-url:https://marketplace-api.wildberries.ru}")
    private String marketplaceBaseUrl;

    @Value("${wb.api.analytics-base-url:https://seller-analytics-api.wildberries.ru}")
    private String analyticsBaseUrl;

    @Bean
    public WebClient wbWebClient() {
        return buildWebClient(contentBaseUrl);
    }

    @Bean
    @Qualifier("wbMarketplaceWebClient")
    public WebClient wbMarketplaceWebClient() {
        return buildWebClient(marketplaceBaseUrl);
    }

    @Bean
    @Qualifier("wbAnalyticsWebClient")
    public WebClient wbAnalyticsWebClient() {
        return buildWebClient(analyticsBaseUrl);
    }

    private WebClient buildWebClient(String baseUrl) {
        HttpClient httpClient = HttpClient.create()
                .option(ChannelOption.CONNECT_TIMEOUT_MILLIS, 30000)
                .responseTimeout(Duration.ofSeconds(30))
                .doOnConnected(conn -> 
                        conn.addHandlerLast(new ReadTimeoutHandler(30))
                            .addHandlerLast(new WriteTimeoutHandler(30)));

        return WebClient.builder()
                .baseUrl(baseUrl)
                .clientConnector(new ReactorClientHttpConnector(httpClient))
                .defaultHeader(HttpHeaders.CONTENT_TYPE, "application/json")
                .filter(logRequest())
                .build();
    }

    private ExchangeFilterFunction logRequest() {
        return ExchangeFilterFunction.ofRequestProcessor(clientRequest -> {
            log.info("Sending WB API Request: {} {}", clientRequest.method(), clientRequest.url());
            // Log headers mask the auth token
            clientRequest.headers().forEach((name, values) -> {
                if (HttpHeaders.AUTHORIZATION.equalsIgnoreCase(name)) {
                    log.debug("Header '{}': [***MASKED***]", name);
                } else {
                    log.debug("Header '{}': {}", name, values);
                }
            });
            return Mono.just(clientRequest);
        });
    }
}
