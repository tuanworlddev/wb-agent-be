package com.tuandev.wb_agent_be.integration.wb.client;

import com.tuandev.wb_agent_be.integration.wb.dto.WbAnalyticsHistoryRequest;
import com.tuandev.wb_agent_be.integration.wb.dto.WbAnalyticsHistoryResponse;
import com.tuandev.wb_agent_be.integration.wb.dto.WbAnalyticsPeriodRequest;
import com.tuandev.wb_agent_be.integration.wb.dto.WbAnalyticsProductsResponse;
import com.tuandev.wb_agent_be.integration.wb.dto.WbCardListRequest;
import com.tuandev.wb_agent_be.integration.wb.dto.WbCardListResponse;
import com.tuandev.wb_agent_be.integration.wb.dto.WbOperationResponse;
import com.tuandev.wb_agent_be.integration.wb.dto.WbStockRequest;
import com.tuandev.wb_agent_be.integration.wb.dto.WbStockResponse;
import com.tuandev.wb_agent_be.integration.wb.dto.WbTagLinkRequest;
import com.tuandev.wb_agent_be.integration.wb.dto.WbTagListResponse;
import com.tuandev.wb_agent_be.integration.wb.dto.WbTagMutationRequest;
import com.tuandev.wb_agent_be.integration.wb.dto.WbWarehouseDto;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;
import reactor.util.retry.Retry;

import java.time.Duration;
import java.util.List;
import java.util.Optional;

@Component
@Slf4j
public class WbApiClient {

    private final WebClient wbContentWebClient;
    private final WebClient wbMarketplaceWebClient;
    private final WebClient wbAnalyticsWebClient;

    public WbApiClient(WebClient wbWebClient,
                       @Qualifier("wbMarketplaceWebClient") WebClient wbMarketplaceWebClient,
                       @Qualifier("wbAnalyticsWebClient") WebClient wbAnalyticsWebClient) {
        this.wbContentWebClient = wbWebClient;
        this.wbMarketplaceWebClient = wbMarketplaceWebClient;
        this.wbAnalyticsWebClient = wbAnalyticsWebClient;
    }

    public Mono<WbCardListResponse> getCardsList(String apiKey, WbCardListRequest request) {
        return exchange(wbContentWebClient.post()
                .uri("/content/v2/get/cards/list")
                .header(HttpHeaders.AUTHORIZATION, apiKey)
                .bodyValue(request), WbCardListResponse.class);
    }

    public Mono<List<WbWarehouseDto>> getWarehouses(String apiKey) {
        return exchange(wbMarketplaceWebClient.get()
                .uri("/api/v3/warehouses")
                .header(HttpHeaders.AUTHORIZATION, apiKey), WbWarehouseDto.listTypeReference());
    }

    public Mono<WbStockResponse> getStocks(String apiKey, Long warehouseId, WbStockRequest request) {
        return exchange(wbMarketplaceWebClient.post()
                .uri("/api/v3/stocks/{warehouseId}", warehouseId)
                .header(HttpHeaders.AUTHORIZATION, apiKey)
                .bodyValue(request), WbStockResponse.class);
    }

    public Mono<WbAnalyticsProductsResponse> getSalesFunnelProducts(String apiKey, WbAnalyticsPeriodRequest request) {
        return exchange(wbAnalyticsWebClient.post()
                .uri("/api/analytics/v3/sales-funnel/products")
                .header(HttpHeaders.AUTHORIZATION, apiKey)
                .bodyValue(request), WbAnalyticsProductsResponse.class);
    }

    public Mono<List<WbAnalyticsHistoryResponse>> getSalesFunnelProductHistory(String apiKey, WbAnalyticsHistoryRequest request) {
        return exchange(wbAnalyticsWebClient.post()
                .uri("/api/analytics/v3/sales-funnel/products/history")
                .header(HttpHeaders.AUTHORIZATION, apiKey)
                .bodyValue(request), WbAnalyticsHistoryResponse.listTypeReference());
    }

    public Mono<WbTagListResponse> getTags(String apiKey) {
        return exchange(wbContentWebClient.get()
                .uri("/content/v2/tags")
                .header(HttpHeaders.AUTHORIZATION, apiKey), WbTagListResponse.class);
    }

    public Mono<WbOperationResponse> createTag(String apiKey, WbTagMutationRequest request) {
        return exchange(wbContentWebClient.post()
                .uri("/content/v2/tag")
                .header(HttpHeaders.AUTHORIZATION, apiKey)
                .bodyValue(request), WbOperationResponse.class);
    }

    public Mono<WbOperationResponse> updateTag(String apiKey, Long tagId, WbTagMutationRequest request) {
        return exchange(wbContentWebClient.patch()
                .uri("/content/v2/tag/{id}", tagId)
                .header(HttpHeaders.AUTHORIZATION, apiKey)
                .bodyValue(request), WbOperationResponse.class);
    }

    public Mono<WbOperationResponse> deleteTag(String apiKey, Long tagId) {
        return exchange(wbContentWebClient.delete()
                .uri("/content/v2/tag/{id}", tagId)
                .header(HttpHeaders.AUTHORIZATION, apiKey), WbOperationResponse.class);
    }

    public Mono<WbOperationResponse> updateCardTags(String apiKey, WbTagLinkRequest request) {
        return exchange(wbContentWebClient.post()
                .uri("/content/v2/tag/nomenclature/link")
                .header(HttpHeaders.AUTHORIZATION, apiKey)
                .bodyValue(request), WbOperationResponse.class);
    }

    public Mono<WbOperationResponse> updateCards(String apiKey, List<java.util.Map<String, Object>> request) {
        return exchange(wbContentWebClient.post()
                .uri("/content/v2/cards/update")
                .header(HttpHeaders.AUTHORIZATION, apiKey)
                .bodyValue(request), WbOperationResponse.class);
    }

    private <T> Mono<T> exchange(WebClient.RequestHeadersSpec<?> requestSpec, Class<T> responseType) {
        return requestSpec.exchangeToMono(response -> handleResponse(response, responseType))
                .retryWhen(defaultRetry());
    }

    private <T> Mono<T> exchange(WebClient.RequestHeadersSpec<?> requestSpec,
                                 org.springframework.core.ParameterizedTypeReference<T> responseType) {
        return requestSpec.exchangeToMono(response -> handleResponse(response, responseType))
                .retryWhen(defaultRetry());
    }

    private Retry defaultRetry() {
        return Retry.fixedDelay(3, Duration.ofSeconds(2))
                .filter(throwable -> throwable instanceof WbApiException wbApiException && wbApiException.isRetryable())
                .onRetryExhaustedThrow((retrySpec, signal) -> signal.failure());
    }

    private <T> Mono<T> handleResponse(org.springframework.web.reactive.function.client.ClientResponse response,
                                       Class<T> responseType) {
        if (response.statusCode().is2xxSuccessful()) {
            return response.bodyToMono(responseType);
        }

        return toError(response);
    }

    private <T> Mono<T> handleResponse(org.springframework.web.reactive.function.client.ClientResponse response,
                                       org.springframework.core.ParameterizedTypeReference<T> responseType) {
        if (response.statusCode().is2xxSuccessful()) {
            return response.bodyToMono(responseType);
        }

        return toError(response);
    }

    private <T> Mono<T> toError(org.springframework.web.reactive.function.client.ClientResponse response) {
        int statusCode = response.statusCode().value();
        Long retryAfterSeconds = parseRetryAfter(response.headers().asHttpHeaders());
        if (response.statusCode().is4xxClientError()) {
            log.error("WB API client error: {}", statusCode);
        } else if (response.statusCode().is5xxServerError()) {
            log.error("WB API server error: {}", statusCode);
        }

        return response.bodyToMono(String.class)
                .defaultIfEmpty("")
                .flatMap(body -> Mono.error(buildException(statusCode, retryAfterSeconds, body)));
    }

    private WbApiException buildException(int statusCode, Long retryAfterSeconds, String body) {
        String prefix = HttpStatusCode.valueOf(statusCode).is5xxServerError() ? "Server error" : "Client error";
        return new WbApiException(prefix + ": " + body, statusCode, retryAfterSeconds);
    }

    private Long parseRetryAfter(HttpHeaders headers) {
        return Optional.ofNullable(headers.getFirst("X-Ratelimit-Retry"))
                .map(value -> {
                    try {
                        return Long.parseLong(value);
                    } catch (NumberFormatException ex) {
                        return null;
                    }
                })
                .orElse(null);
    }
}
