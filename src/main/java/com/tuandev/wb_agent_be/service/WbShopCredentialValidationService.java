package com.tuandev.wb_agent_be.service;

import com.tuandev.wb_agent_be.integration.wb.client.WbApiClient;
import com.tuandev.wb_agent_be.integration.wb.dto.WbCardListRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
public class WbShopCredentialValidationService {

    private final WbApiClient wbApiClient;

    public void validateOrThrow(String apiKey) {
        try {
            wbApiClient.getCardsList(apiKey, validationRequest()).block();
        } catch (Exception ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Wildberries API key validation failed");
        }
    }

    private WbCardListRequest validationRequest() {
        return WbCardListRequest.builder()
                .settings(WbCardListRequest.Settings.builder()
                        .sort(WbCardListRequest.Sort.builder().ascending(true).build())
                        .cursor(WbCardListRequest.Cursor.builder()
                                .limit(1)
                                .build())
                        .filter(WbCardListRequest.Filter.builder()
                                .withPhoto(-1)
                                .build())
                        .build())
                .build();
    }
}
