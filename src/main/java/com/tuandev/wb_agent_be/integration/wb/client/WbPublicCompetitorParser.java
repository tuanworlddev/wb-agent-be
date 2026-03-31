package com.tuandev.wb_agent_be.integration.wb.client;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

@Component
public class WbPublicCompetitorParser {

    private final ObjectMapper objectMapper;

    public WbPublicCompetitorParser(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public Long extractNmIdFromUrl(String url) {
        if (url == null || url.isBlank()) {
            return null;
        }
        java.util.regex.Matcher matcher = java.util.regex.Pattern.compile("/catalog/(\\d+)/").matcher(url);
        if (matcher.find()) {
            return Long.parseLong(matcher.group(1));
        }
        matcher = java.util.regex.Pattern.compile("(?:nm|nmId|nm_id)=(\\d+)").matcher(url);
        if (matcher.find()) {
            return Long.parseLong(matcher.group(1));
        }
        return null;
    }

    public Map<String, Object> extractFirstProduct(JsonNode root) {
        JsonNode productsNode = root.path("data").path("products");
        if (productsNode.isArray() && !productsNode.isEmpty()) {
            return objectMapper.convertValue(productsNode.get(0), new TypeReference<>() {});
        }
        return null;
    }

    public Map<String, Object> extractProductByNmId(JsonNode root, Long competitorNmId) {
        JsonNode productsNode = root.path("data").path("products");
        if (!productsNode.isArray()) {
            return null;
        }
        for (JsonNode node : productsNode) {
            long id = node.path("id").asLong(node.path("nmId").asLong(-1));
            if (id == competitorNmId) {
                return objectMapper.convertValue(node, new TypeReference<>() {});
            }
        }
        return null;
    }

    public WbPublicCompetitorClient.ObservedCompetitorSnapshot parseProductMap(Map<String, Object> product, Long fallbackNmId) {
        Long competitorNmId = longValue(product, "id");
        if (competitorNmId == null) {
            competitorNmId = longValue(product, "nmId");
        }
        if (competitorNmId == null) {
            competitorNmId = fallbackNmId;
        }

        String title = stringValue(product, "name");
        if (title == null) {
            title = stringValue(product, "title");
        }
        if (title == null) {
            title = stringValue(product, "imt_name");
        }

        BigDecimal price = moneyValue(product, "salePriceU");
        if (price == null) {
            price = moneyValue(product, "priceU");
        }
        if (price == null) {
            price = decimalValue(product, "salePrice");
        }
        if (price == null) {
            price = decimalValue(product, "price");
        }

        BigDecimal rating = decimalValue(product, "rating");
        if (rating == null) {
            rating = decimalValue(product, "reviewRating");
        }

        Integer reviewCount = intValue(product, "feedbacks");
        if (reviewCount == null) {
            reviewCount = intValue(product, "feedbackCount");
        }

        Integer imageCount = intValue(product, "pics");
        if (imageCount == null) {
            imageCount = intValue(product, "picsCnt");
        }
        if (imageCount == null) {
            imageCount = listSize(product, "photos");
        }
        if (imageCount == null) {
            imageCount = nestedIntValue(product, "media", "imagesCount");
        }
        if (imageCount == null) {
            imageCount = nestedIntValue(product, "media", "photo_count");
        }

        Integer attributeRichness = listSize(product, "options");
        if (attributeRichness == null) {
            attributeRichness = listSize(product, "sizes");
        }
        if (attributeRichness == null) {
            attributeRichness = listSize(product, "colors");
        }
        if (attributeRichness == null) {
            attributeRichness = listSize(product, "characteristics");
        }
        if (attributeRichness == null) {
            attributeRichness = 0;
        }

        return new WbPublicCompetitorClient.ObservedCompetitorSnapshot(
                competitorNmId,
                title,
                price,
                rating,
                reviewCount,
                imageCount,
                attributeRichness,
                product
        );
    }

    private String stringValue(Map<String, Object> product, String key) {
        Object value = product.get(key);
        return value == null ? null : String.valueOf(value);
    }

    private Long longValue(Map<String, Object> product, String key) {
        Object value = product.get(key);
        if (value instanceof Number number) {
            return number.longValue();
        }
        if (value instanceof String string && !string.isBlank()) {
            try {
                return Long.parseLong(string);
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        return null;
    }

    private Integer intValue(Map<String, Object> product, String key) {
        Object value = product.get(key);
        if (value instanceof Number number) {
            return number.intValue();
        }
        if (value instanceof String string && !string.isBlank()) {
            try {
                return Integer.parseInt(string);
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        return null;
    }

    private Integer nestedIntValue(Map<String, Object> product, String parentKey, String childKey) {
        Object parent = product.get(parentKey);
        if (parent instanceof Map<?, ?> map) {
            Object value = map.get(childKey);
            if (value instanceof Number number) {
                return number.intValue();
            }
        }
        return null;
    }

    private Integer listSize(Map<String, Object> product, String key) {
        Object value = product.get(key);
        if (value instanceof List<?> list) {
            return list.size();
        }
        if (value instanceof Map<?, ?> map) {
            return map.size();
        }
        return null;
    }

    private BigDecimal moneyValue(Map<String, Object> product, String key) {
        Object value = product.get(key);
        if (value instanceof Number number) {
            return BigDecimal.valueOf(number.doubleValue())
                    .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
        }
        return null;
    }

    private BigDecimal decimalValue(Map<String, Object> product, String key) {
        Object value = product.get(key);
        if (value instanceof Number number) {
            return BigDecimal.valueOf(number.doubleValue()).setScale(2, RoundingMode.HALF_UP);
        }
        if (value instanceof String string && !string.isBlank()) {
            try {
                return new BigDecimal(string).setScale(2, RoundingMode.HALF_UP);
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        return null;
    }
}
