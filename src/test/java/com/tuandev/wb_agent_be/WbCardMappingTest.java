package com.tuandev.wb_agent_be;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tuandev.wb_agent_be.integration.wb.dto.WbCardListResponse;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

public class WbCardMappingTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    public void testMappingWbResponse() throws Exception {
        String json = """
                {
                    "cards": [
                        {
                            "nmID": 12345,
                            "imtID": 54321,
                            "nmUUID": "uuid-1234",
                            "vendorCode": "vc-01",
                            "title": "Test Title",
                            "sizes": [
                                {
                                    "chrtID": 9999,
                                    "techSize": "44",
                                    "wbSize": "48",
                                    "skus": ["sku1"]
                                }
                            ]
                        }
                    ],
                    "cursor": {
                        "updatedAt": "2025-09-08T09:58:03Z",
                        "nmID": 12345,
                        "total": 1
                    }
                }
                """;
        
        WbCardListResponse response = objectMapper.readValue(json, WbCardListResponse.class);
        assertNotNull(response);
        assertEquals(1, response.getCards().size());
        assertEquals(12345L, response.getCards().get(0).getNmId());
        assertEquals(54321L, response.getCards().get(0).getImtId());
        assertEquals("vc-01", response.getCards().get(0).getVendorCode());
        assertEquals(1, response.getCards().get(0).getSizes().size());
        assertEquals(9999L, response.getCards().get(0).getSizes().get(0).getChrtId());
        assertNotNull(response.getCursor());
        assertEquals(12345L, response.getCursor().getNmId());
    }
}
