package com.tuandev.wb_agent_be.integration.wb.client;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tuandev.wb_agent_be.config.CompetitorProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

@Component
@RequiredArgsConstructor
@Slf4j
public class WbPublicCompetitorClient {

    private static final String USER_AGENT = "Mozilla/5.0 (compatible; wb-agent-competitor/1.0)";

    private final CompetitorProperties competitorProperties;
    private final ObjectMapper objectMapper;
    private final WbPublicCompetitorParser parser;

    public ObservedCompetitorSnapshot observeProduct(Long competitorNmId, String queryHint) {
        ObservedCompetitorSnapshot basketResult = fetchBasketCard(competitorNmId);
        if (basketResult != null) {
            return basketResult;
        }

        if (queryHint != null && !queryHint.isBlank()) {
            ObservedCompetitorSnapshot searchResult = searchByQueryHint(competitorNmId, queryHint);
            if (searchResult != null) {
                return searchResult;
            }
        }

        ObservedCompetitorSnapshot directResult = fetchDirectProduct(competitorNmId);
        if (directResult != null) {
            return directResult;
        }

        if (queryHint == null || queryHint.isBlank()) {
            ObservedCompetitorSnapshot numericSearch = searchByQueryHint(competitorNmId, competitorNmId.toString());
            if (numericSearch != null) {
                return numericSearch;
            }
        }

        throw new IllegalStateException("Unable to resolve competitor snapshot for nmId " + competitorNmId);
    }

    private ObservedCompetitorSnapshot fetchBasketCard(Long competitorNmId) {
        long volume = competitorNmId / 100_000L;
        long part = competitorNmId / 1_000L;

        for (Integer basketNumber : candidateBasketNumbers(volume)) {
            String body = getAbsoluteJson("https://basket-%02d.wbbasket.ru/vol%d/part%d/%d/info/ru/card.json"
                    .formatted(basketNumber, volume, part, competitorNmId));
            if (body == null || body.isBlank() || body.startsWith("<!DOCTYPE html>")) {
                continue;
            }
            try {
                JsonNode json = objectMapper.readTree(body);
                Map<String, Object> product = objectMapper.convertValue(json, Map.class);
                return parser.parseProductMap(product, competitorNmId);
            } catch (Exception ex) {
                log.debug("Public basket competitor payload parse failed for nmId {}", competitorNmId, ex);
            }
        }
        return null;
    }

    private ObservedCompetitorSnapshot fetchDirectProduct(Long competitorNmId) {
        String body = getJson(
                competitorProperties.getCatalogBaseUrl(),
                "/catalog/product-card/v5/catalog?appType=1&curr=rub&dest=-1257786&lang=ru&nm={nmId}",
                competitorNmId
        );
        if (body == null || body.isBlank() || body.startsWith("<!DOCTYPE html>")) {
            return null;
        }
        try {
            JsonNode json = objectMapper.readTree(body);
            Map<String, Object> product = parser.extractFirstProduct(json);
            if (product == null) {
                return null;
            }
            return parser.parseProductMap(product, competitorNmId);
        } catch (Exception ex) {
            log.debug("Public direct competitor payload parse failed for nmId {}", competitorNmId, ex);
            return null;
        }
    }

    private ObservedCompetitorSnapshot searchByQueryHint(Long competitorNmId, String queryHint) {
        String body = getJson(
                competitorProperties.getSearchBaseUrl(),
                "/exactmatch/ru/common/v13/search?appType=1&curr=rub&dest=-1257786&lang=ru&page=1&query={query}&resultset=catalog&sort=popular&spp=0&suppressSpellcheck=false",
                queryHint
        );
        if (body == null || body.isBlank() || body.startsWith("<!DOCTYPE html>")) {
            return null;
        }
        try {
            JsonNode json = objectMapper.readTree(body);
            Map<String, Object> product = parser.extractProductByNmId(json, competitorNmId);
            if (product == null) {
                return null;
            }
            return parser.parseProductMap(product, competitorNmId);
        } catch (Exception ex) {
            log.debug("Public competitor search payload parse failed for nmId {}", competitorNmId, ex);
            return null;
        }
    }

    private String getJson(String baseUrl, String uriTemplate, Object... uriVariables) {
        RestClient client = RestClient.builder()
                .baseUrl(baseUrl)
                .defaultHeader(HttpHeaders.USER_AGENT, USER_AGENT)
                .defaultHeader(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE + ", text/plain, */*")
                .defaultHeader(HttpHeaders.REFERER, "https://www.wildberries.ru/")
                .build();
        try {
            return client.get()
                    .uri(uriTemplate, uriVariables)
                    .retrieve()
                    .onStatus(HttpStatusCode::isError, (request, response) -> {
                        throw new RestClientException("WB public competitor request failed with status " + response.getStatusCode());
                    })
                    .body(String.class);
        } catch (RestClientException ex) {
            log.debug("Public competitor request failed for {}{}", baseUrl, uriTemplate, ex);
            return null;
        }
    }

    private String getAbsoluteJson(String absoluteUrl) {
        RestClient client = RestClient.builder()
                .defaultHeader(HttpHeaders.USER_AGENT, USER_AGENT)
                .defaultHeader(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE + ", text/plain, */*")
                .defaultHeader(HttpHeaders.REFERER, "https://www.wildberries.ru/")
                .build();
        try {
            return client.get()
                    .uri(absoluteUrl)
                    .retrieve()
                    .onStatus(HttpStatusCode::isError, (request, response) -> {
                        throw new RestClientException("WB public competitor request failed with status " + response.getStatusCode());
                    })
                    .body(String.class);
        } catch (RestClientException ex) {
            log.debug("Public competitor request failed for {}", absoluteUrl, ex);
            return null;
        }
    }

    private List<Integer> candidateBasketNumbers(long volume) {
        int guess = (int) Math.max(1, Math.min(99, ((volume - 1) / 188) + 1));
        LinkedHashSet<Integer> candidates = new LinkedHashSet<>();
        candidates.add(guess);
        if (guess > 1) {
            candidates.add(guess - 1);
        }
        candidates.add(guess + 1);

        List<Integer> result = new ArrayList<>();
        for (Integer candidate : candidates) {
            if (candidate != null && candidate >= 1 && candidate <= 99) {
                result.add(candidate);
            }
        }
        return result;
    }

    public record ObservedCompetitorSnapshot(
            Long competitorNmId,
            String title,
            java.math.BigDecimal price,
            java.math.BigDecimal rating,
            Integer reviewCount,
            Integer imageCount,
            Integer attributeRichness,
            Map<String, Object> rawPayload
    ) {
    }
}
