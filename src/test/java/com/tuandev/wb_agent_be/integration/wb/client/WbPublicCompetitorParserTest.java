package com.tuandev.wb_agent_be.integration.wb.client;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class WbPublicCompetitorParserTest {

    private final WbPublicCompetitorParser parser = new WbPublicCompetitorParser(new ObjectMapper());

    @Test
    void parsesStructuredProductPayload() {
        Map<String, Object> payload = Map.of(
                "id", 123456789L,
                "name", "Competitor Coat",
                "salePriceU", 259900,
                "rating", 4.8,
                "feedbacks", 132,
                "pics", 6,
                "options", java.util.List.of(1, 2, 3, 4)
        );

        WbPublicCompetitorClient.ObservedCompetitorSnapshot parsed = parser.parseProductMap(payload, 123456789L);

        assertEquals(123456789L, parsed.competitorNmId());
        assertEquals("Competitor Coat", parsed.title());
        assertEquals(new BigDecimal("2599.00"), parsed.price());
        assertEquals(new BigDecimal("4.80"), parsed.rating());
        assertEquals(132, parsed.reviewCount());
        assertEquals(6, parsed.imageCount());
        assertEquals(4, parsed.attributeRichness());
    }

    @Test
    void handlesMissingOptionalFieldsGracefullyAndExtractsNmIdFromUrl() {
        Map<String, Object> payload = Map.of(
                "name", "Minimal competitor",
                "colors", java.util.List.of("black", "gray")
        );

        WbPublicCompetitorClient.ObservedCompetitorSnapshot parsed = parser.parseProductMap(payload, 99887766L);

        assertEquals(99887766L, parsed.competitorNmId());
        assertEquals("Minimal competitor", parsed.title());
        assertNull(parsed.price());
        assertNull(parsed.rating());
        assertNull(parsed.reviewCount());
        assertNull(parsed.imageCount());
        assertEquals(2, parsed.attributeRichness());
        assertEquals(99887766L, parser.extractNmIdFromUrl("https://www.wildberries.ru/catalog/99887766/detail.aspx"));
    }
}
