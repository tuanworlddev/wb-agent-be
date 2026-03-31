package com.tuandev.wb_agent_be.service;

import com.tuandev.wb_agent_be.domain.entity.ActionType;
import com.tuandev.wb_agent_be.domain.entity.WbActionPlanEntity;
import com.tuandev.wb_agent_be.integration.wb.dto.WbCardDto;
import com.tuandev.wb_agent_be.integration.wb.dto.WbCardListRequest;
import com.tuandev.wb_agent_be.integration.wb.dto.WbCardListResponse;
import com.tuandev.wb_agent_be.integration.wb.dto.WbCardSizeDto;
import com.tuandev.wb_agent_be.domain.entity.WbShopCredentialsEntity;
import com.tuandev.wb_agent_be.domain.repository.WbShopCredentialsRepository;
import com.tuandev.wb_agent_be.integration.wb.client.WbApiClient;
import com.tuandev.wb_agent_be.integration.wb.dto.WbOperationResponse;
import com.tuandev.wb_agent_be.integration.wb.dto.WbTagLinkRequest;
import com.tuandev.wb_agent_be.integration.wb.dto.WbTagDto;
import com.tuandev.wb_agent_be.integration.wb.dto.WbTagListResponse;
import com.tuandev.wb_agent_be.integration.wb.dto.WbTagMutationRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class SafeWriteActionService {

    static final String DEFAULT_TAG_COLOR = "D1CFD7";

    private static final Set<ActionType> ALLOWED_ACTIONS = Set.of(
            ActionType.CREATE_SELLER_TAG,
            ActionType.ASSIGN_SELLER_TAG_TO_CARD,
            ActionType.UPDATE_CARD_DESCRIPTION,
            ActionType.UPDATE_SELLER_TAG,
            ActionType.DELETE_SELLER_TAG
    );

    private static final Set<String> ALLOWED_TAG_COLORS = Set.of(
            "D1CFD7",
            "FEE0E0",
            "ECDAFF",
            "E4EAFF",
            "DEF1DD",
            "FFECC7"
    );

    private final WbShopCredentialsRepository credentialsRepository;
    private final WbCredentialsCryptoService credentialsCryptoService;
    private final WbApiClient wbApiClient;

    public Map<String, Object> validateAndNormalize(ActionType actionType, Map<String, Object> payload) {
        assertAllowed(actionType);
        return switch (actionType) {
            case CREATE_SELLER_TAG -> validateCreateSellerTagPayload(payload);
            case ASSIGN_SELLER_TAG_TO_CARD -> validateAssignSellerTagToCardPayload(payload);
            case UPDATE_CARD_DESCRIPTION -> validateUpdateCardDescriptionPayload(payload);
            case UPDATE_SELLER_TAG -> validateUpdateSellerTagPayload(payload);
            case DELETE_SELLER_TAG -> validateDeleteSellerTagPayload(payload);
            default -> throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unsupported safe write action type");
        };
    }

    public Map<String, Object> executeApprovedWriteAction(WbActionPlanEntity actionPlan) {
        assertAllowed(actionPlan.getActionType());
        if (actionPlan.getApprovedAt() == null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Safe write actions require explicit approval before execution");
        }

        String apiKey = apiKeyForShop(actionPlan.getShop().getShopId());
        Map<String, Object> payload = validateAndNormalize(actionPlan.getActionType(), actionPlan.getProposedPayload());

        return switch (actionPlan.getActionType()) {
            case CREATE_SELLER_TAG -> executeCreateSellerTag(payload, apiKey);
            case ASSIGN_SELLER_TAG_TO_CARD -> executeAssignSellerTagToCard(payload, apiKey);
            case UPDATE_CARD_DESCRIPTION -> executeUpdateCardDescription(payload, apiKey);
            case UPDATE_SELLER_TAG -> executeUpdateSellerTag(payload, apiKey);
            case DELETE_SELLER_TAG -> executeDeleteSellerTag(payload, apiKey);
            default -> throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unsupported safe write action type");
        };
    }

    private Map<String, Object> executeCreateSellerTag(Map<String, Object> payload, String apiKey) {
        String tagName = String.valueOf(payload.get("tagName"));
        String tagColor = String.valueOf(payload.get("tagColor"));

        List<WbTagDto> beforeTags = loadTags(apiKey);
        WbTagDto existing = beforeTags.stream()
                .filter(tag -> tagName.equals(tag.getName()))
                .findFirst()
                .orElse(null);

        Map<String, Object> requestPayload = Map.of(
                "name", tagName,
                "color", tagColor
        );

        if (existing != null) {
            return auditDetails(
                    "CREATE_SELLER_TAG",
                    false,
                    requestPayload,
                    Map.of(
                            "resolvedTagId", existing.getId(),
                            "tagName", existing.getName(),
                            "tagColor", existing.getColor(),
                            "alreadyExists", true,
                            "tagCountAfter", beforeTags.size()
                    )
            );
        }

        WbOperationResponse createResponse = wbApiClient.createTag(apiKey, WbTagMutationRequest.builder()
                        .name(tagName)
                        .color(tagColor)
                        .build())
                .block();
        assertNoEmbeddedError(createResponse, "Tag creation failed");

        List<WbTagDto> afterTags = loadTags(apiKey);
        WbTagDto created = afterTags.stream()
                .filter(tag -> tagName.equals(tag.getName()))
                .findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_GATEWAY, "WB tag creation completed, but the tag could not be resolved afterward"));

        log.info("Executed safe WB write action CREATE_SELLER_TAG tagId={} tagName={}", created.getId(), created.getName());
        return auditDetails(
                "CREATE_SELLER_TAG",
                true,
                requestPayload,
                Map.of(
                        "resolvedTagId", created.getId(),
                        "tagName", created.getName(),
                        "tagColor", created.getColor(),
                        "alreadyExists", false,
                        "tagCountAfter", afterTags.size()
                )
        );
    }

    private Map<String, Object> executeDeleteSellerTag(Map<String, Object> payload, String apiKey) {
        Long tagId = longValue(payload.get("tagId"));
        String expectedTagName = payload.get("tagName") == null ? null : String.valueOf(payload.get("tagName"));

        List<WbTagDto> beforeTags = loadTags(apiKey);
        WbTagDto targetTag = beforeTags.stream()
                .filter(tag -> Objects.equals(tag.getId(), tagId))
                .findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "The target tag no longer exists in WB"));

        if (expectedTagName != null && !expectedTagName.equals(targetTag.getName())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The target tag does not match the approved payload");
        }

        WbOperationResponse deleteResponse = wbApiClient.deleteTag(apiKey, tagId).block();
        assertNoEmbeddedError(deleteResponse, "Tag deletion failed");

        List<WbTagDto> afterTags = loadTags(apiKey);
        boolean deleted = afterTags.stream().noneMatch(tag -> Objects.equals(tag.getId(), tagId));
        if (!deleted) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "WB tag deletion completed, but the tag is still visible afterward");
        }

        log.info("Executed safe WB write action DELETE_SELLER_TAG tagId={} tagName={}", tagId, targetTag.getName());
        return auditDetails(
                "DELETE_SELLER_TAG",
                true,
                Map.of(
                        "tagId", tagId,
                        "tagName", targetTag.getName()
                ),
                Map.of(
                        "deletedTagId", tagId,
                        "deletedTagName", targetTag.getName(),
                        "tagCountAfter", afterTags.size()
                )
        );
    }

    private Map<String, Object> executeUpdateSellerTag(Map<String, Object> payload, String apiKey) {
        Long tagId = longValue(payload.get("tagId"));
        String tagName = String.valueOf(payload.get("tagName"));
        String tagColor = String.valueOf(payload.get("tagColor"));
        String expectedCurrentName = payload.get("expectedCurrentName") == null
                ? null
                : String.valueOf(payload.get("expectedCurrentName"));

        List<WbTagDto> beforeTags = loadTags(apiKey);
        WbTagDto targetTag = beforeTags.stream()
                .filter(tag -> Objects.equals(tag.getId(), tagId))
                .findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "The target tag no longer exists in WB"));

        if (expectedCurrentName != null && !expectedCurrentName.equals(targetTag.getName())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The target tag does not match the approved payload");
        }

        Map<String, Object> requestPayload = new LinkedHashMap<>();
        requestPayload.put("tagId", tagId);
        requestPayload.put("name", tagName);
        requestPayload.put("color", tagColor);
        if (expectedCurrentName != null) {
            requestPayload.put("expectedCurrentName", expectedCurrentName);
        }

        if (tagName.equals(targetTag.getName()) && tagColor.equals(targetTag.getColor())) {
            return auditDetails(
                    "UPDATE_SELLER_TAG",
                    false,
                    requestPayload,
                    Map.of(
                            "updatedTagId", tagId,
                            "beforeTagName", targetTag.getName(),
                            "afterTagName", targetTag.getName(),
                            "beforeTagColor", targetTag.getColor(),
                            "afterTagColor", targetTag.getColor(),
                            "alreadyMatches", true
                    )
            );
        }

        WbOperationResponse updateResponse = wbApiClient.updateTag(apiKey, tagId, WbTagMutationRequest.builder()
                        .name(tagName)
                        .color(tagColor)
                        .build())
                .block();
        assertNoEmbeddedError(updateResponse, "Tag update failed");

        List<WbTagDto> afterTags = loadTags(apiKey);
        WbTagDto updated = afterTags.stream()
                .filter(tag -> Objects.equals(tag.getId(), tagId))
                .findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_GATEWAY, "WB tag update completed, but the tag could not be resolved afterward"));

        if (!tagName.equals(updated.getName()) || !tagColor.equals(updated.getColor())) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "WB tag update completed, but the tag state did not match the approved payload");
        }

        log.info("Executed safe WB write action UPDATE_SELLER_TAG tagId={} beforeName={} afterName={}",
                tagId,
                targetTag.getName(),
                updated.getName());
        return auditDetails(
                "UPDATE_SELLER_TAG",
                true,
                requestPayload,
                Map.of(
                        "updatedTagId", tagId,
                        "beforeTagName", targetTag.getName(),
                        "afterTagName", updated.getName(),
                        "beforeTagColor", targetTag.getColor(),
                        "afterTagColor", updated.getColor(),
                        "alreadyMatches", false
                )
        );
    }

    private Map<String, Object> executeAssignSellerTagToCard(Map<String, Object> payload, String apiKey) {
        Long nmId = longValue(payload.get("nmId"));
        Long tagId = longValue(payload.get("tagId"));
        Long cardId = longValue(payload.get("cardId"));
        String expectedTagName = normalizeOptionalTagName(payload.get("tagName"));
        Set<Long> expectedCurrentTagIds = parseExpectedCurrentTagIds(payload.get("expectedCurrentTagIds"));

        if (nmId == null || nmId <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "ASSIGN_SELLER_TAG_TO_CARD requires a positive nmId");
        }
        if (tagId == null || tagId <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "ASSIGN_SELLER_TAG_TO_CARD requires a positive tagId");
        }

        List<WbTagDto> availableTags = loadTags(apiKey);
        WbTagDto targetTag = availableTags.stream()
                .filter(tag -> Objects.equals(tag.getId(), tagId))
                .findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "The approved seller tag no longer exists in WB"));
        if (expectedTagName != null && !expectedTagName.equals(targetTag.getName())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The approved seller tag does not match the current WB tag state");
        }

        CardTagState beforeState = loadCardTagState(apiKey, nmId);
        if (expectedCurrentTagIds != null && !expectedCurrentTagIds.equals(beforeState.tagIds())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The card's current tag set no longer matches the approved payload");
        }

        LinkedHashSet<Long> nextTagIds = new LinkedHashSet<>(beforeState.tagIds());
        boolean added = nextTagIds.add(tagId);
        Map<String, Object> requestPayload = new LinkedHashMap<>();
        requestPayload.put("cardId", cardId);
        requestPayload.put("nmId", nmId);
        requestPayload.put("tagId", tagId);
        requestPayload.put("tagIdsApplied", List.copyOf(nextTagIds));
        if (expectedTagName != null) {
            requestPayload.put("tagName", expectedTagName);
        }
        if (expectedCurrentTagIds != null) {
            requestPayload.put("expectedCurrentTagIds", List.copyOf(expectedCurrentTagIds));
        }

        if (!added) {
            return auditDetails(
                    "ASSIGN_SELLER_TAG_TO_CARD",
                    false,
                    requestPayload,
                    Map.of(
                            "cardId", cardId,
                            "nmId", nmId,
                            "assignedTagId", tagId,
                            "assignedTagName", targetTag.getName(),
                            "beforeTagIds", List.copyOf(beforeState.tagIds()),
                            "afterTagIds", List.copyOf(beforeState.tagIds()),
                            "alreadyAssigned", true
                    )
            );
        }

        WbOperationResponse linkResponse = wbApiClient.updateCardTags(apiKey, WbTagLinkRequest.builder()
                        .nmId(nmId)
                        .tagIds(List.copyOf(nextTagIds))
                        .build())
                .block();
        assertNoEmbeddedError(linkResponse, "Card tag assignment failed");

        CardTagState afterState = waitForCardTagState(apiKey, nmId, state -> state.tagIds().contains(tagId));
        if (!afterState.tagIds().contains(tagId)) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "WB card tag assignment completed, but the tag is not visible afterward");
        }

        log.info("Executed safe WB write action ASSIGN_SELLER_TAG_TO_CARD nmId={} tagId={}", nmId, tagId);
        return auditDetails(
                "ASSIGN_SELLER_TAG_TO_CARD",
                true,
                requestPayload,
                Map.of(
                        "cardId", cardId,
                        "nmId", nmId,
                        "assignedTagId", tagId,
                        "assignedTagName", targetTag.getName(),
                        "beforeTagIds", List.copyOf(beforeState.tagIds()),
                        "afterTagIds", List.copyOf(afterState.tagIds()),
                        "alreadyAssigned", false
                )
        );
    }

    private Map<String, Object> executeUpdateCardDescription(Map<String, Object> payload, String apiKey) {
        Long nmId = longValue(payload.get("nmId"));
        Long cardId = longValue(payload.get("cardId"));
        String newDescription = normalizeDescription(payload.get("newDescription"));
        String expectedCurrentDescriptionHash = normalizeOptionalHash(payload.get("expectedCurrentDescriptionHash"));

        if (nmId == null || nmId <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "UPDATE_CARD_DESCRIPTION requires a positive nmId");
        }
        if (cardId == null || cardId <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "UPDATE_CARD_DESCRIPTION requires a positive cardId");
        }

        WbCardDto liveCard = loadCardState(apiKey, nmId);
        String beforeDescription = normalizeNullableText(liveCard.getDescription());
        if (expectedCurrentDescriptionHash != null
                && !expectedCurrentDescriptionHash.equals(sha256Hex(beforeDescription))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The card description no longer matches the approved baseline");
        }

        enforceDescriptionMicroUpdate(beforeDescription, newDescription);

        Map<String, Object> requestPayload = new LinkedHashMap<>();
        requestPayload.put("cardId", cardId);
        requestPayload.put("nmId", nmId);
        requestPayload.put("expectedCurrentDescriptionHash", expectedCurrentDescriptionHash);
        requestPayload.put("newDescriptionHash", sha256Hex(newDescription));
        requestPayload.put("newDescriptionLength", newDescription.length());
        requestPayload.put("newDescriptionPreview", preview(newDescription));

        if (Objects.equals(beforeDescription, newDescription)) {
            return auditDetails(
                    "UPDATE_CARD_DESCRIPTION",
                    false,
                    requestPayload,
                    Map.of(
                            "cardId", cardId,
                            "nmId", nmId,
                            "beforeDescriptionHash", sha256Hex(beforeDescription),
                            "afterDescriptionHash", sha256Hex(beforeDescription),
                            "beforeDescriptionLength", beforeDescription.length(),
                            "afterDescriptionLength", beforeDescription.length(),
                            "beforeDescriptionPreview", preview(beforeDescription),
                            "afterDescriptionPreview", preview(beforeDescription),
                            "alreadyMatches", true
                    )
            );
        }

        WbOperationResponse updateResponse = wbApiClient.updateCards(apiKey, List.of(buildCardDescriptionUpdateRequest(liveCard, newDescription))).block();
        assertNoEmbeddedError(updateResponse, "Card description update failed");

        WbCardDto afterCard = waitForCardState(apiKey, nmId, card -> Objects.equals(normalizeNullableText(card.getDescription()), newDescription));
        String afterDescription = normalizeNullableText(afterCard.getDescription());
        if (!Objects.equals(afterDescription, newDescription)) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "WB card update completed, but the description did not match the approved payload afterward");
        }

        log.info("Executed safe WB write action UPDATE_CARD_DESCRIPTION nmId={} cardId={}", nmId, cardId);
        return auditDetails(
                "UPDATE_CARD_DESCRIPTION",
                true,
                requestPayload,
                Map.of(
                        "cardId", cardId,
                        "nmId", nmId,
                        "beforeDescriptionHash", sha256Hex(beforeDescription),
                        "afterDescriptionHash", sha256Hex(afterDescription),
                        "beforeDescriptionLength", beforeDescription.length(),
                        "afterDescriptionLength", afterDescription.length(),
                        "beforeDescriptionPreview", preview(beforeDescription),
                        "afterDescriptionPreview", preview(afterDescription),
                        "alreadyMatches", false
                )
        );
    }

    private Map<String, Object> validateCreateSellerTagPayload(Map<String, Object> payload) {
        String tagName = normalizeTagName(payload.get("tagName"));
        String tagColor = normalizeTagColor(payload.get("tagColor"));
        return Map.of(
                "tagName", tagName,
                "tagColor", tagColor
        );
    }

    private Map<String, Object> validateUpdateSellerTagPayload(Map<String, Object> payload) {
        Long tagId = longValue(payload.get("tagId"));
        if (tagId == null || tagId <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "UPDATE_SELLER_TAG requires a positive tagId");
        }
        String tagName = normalizeTagName(payload.get("tagName"));
        String tagColor = normalizeTagColor(payload.get("tagColor"));
        String expectedCurrentName = normalizeOptionalTagName(payload.get("expectedCurrentName"));

        Map<String, Object> normalized = new LinkedHashMap<>();
        normalized.put("tagId", tagId);
        normalized.put("tagName", tagName);
        normalized.put("tagColor", tagColor);
        if (expectedCurrentName != null) {
            normalized.put("expectedCurrentName", expectedCurrentName);
        }
        return normalized;
    }

    private Map<String, Object> validateUpdateCardDescriptionPayload(Map<String, Object> payload) {
        Long cardId = longValue(payload.get("cardId"));
        if (cardId == null || cardId <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "UPDATE_CARD_DESCRIPTION requires a positive cardId");
        }
        Long nmId = longValue(payload.get("nmId"));
        if (nmId == null || nmId <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "UPDATE_CARD_DESCRIPTION requires a positive nmId");
        }
        String newDescription = normalizeDescription(payload.get("newDescription"));
        String expectedCurrentDescriptionHash = normalizeOptionalHash(payload.get("expectedCurrentDescriptionHash"));

        Map<String, Object> normalized = new LinkedHashMap<>();
        normalized.put("cardId", cardId);
        normalized.put("nmId", nmId);
        normalized.put("newDescription", newDescription);
        if (expectedCurrentDescriptionHash != null) {
            normalized.put("expectedCurrentDescriptionHash", expectedCurrentDescriptionHash);
        }
        return normalized;
    }

    private Map<String, Object> validateAssignSellerTagToCardPayload(Map<String, Object> payload) {
        Long cardId = longValue(payload.get("cardId"));
        if (cardId == null || cardId <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "ASSIGN_SELLER_TAG_TO_CARD requires a positive cardId");
        }
        Long nmId = longValue(payload.get("nmId"));
        if (nmId == null || nmId <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "ASSIGN_SELLER_TAG_TO_CARD requires a positive nmId");
        }
        Long tagId = longValue(payload.get("tagId"));
        if (tagId == null || tagId <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "ASSIGN_SELLER_TAG_TO_CARD requires a positive tagId");
        }
        String tagName = normalizeOptionalTagName(payload.get("tagName"));
        Set<Long> expectedCurrentTagIds = parseExpectedCurrentTagIds(payload.get("expectedCurrentTagIds"));

        Map<String, Object> normalized = new LinkedHashMap<>();
        normalized.put("cardId", cardId);
        normalized.put("nmId", nmId);
        normalized.put("tagId", tagId);
        if (tagName != null) {
            normalized.put("tagName", tagName);
        }
        if (expectedCurrentTagIds != null) {
            normalized.put("expectedCurrentTagIds", List.copyOf(expectedCurrentTagIds));
        }
        return normalized;
    }

    private Map<String, Object> validateDeleteSellerTagPayload(Map<String, Object> payload) {
        Long tagId = longValue(payload.get("tagId"));
        if (tagId == null || tagId <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "DELETE_SELLER_TAG requires a positive tagId");
        }
        String tagName = payload.get("tagName") == null ? null : normalizeOptionalTagName(payload.get("tagName"));
        Map<String, Object> normalized = new LinkedHashMap<>();
        normalized.put("tagId", tagId);
        if (tagName != null) {
            normalized.put("tagName", tagName);
        }
        return normalized;
    }

    private String normalizeDescription(Object rawValue) {
        String description = normalizeNullableText(rawValue == null ? null : String.valueOf(rawValue));
        if (description.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "newDescription is required");
        }
        if (description.length() > 5000) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "newDescription must be 5000 characters or fewer");
        }
        return description;
    }

    private String normalizeOptionalHash(Object rawValue) {
        if (rawValue == null) {
            return null;
        }
        String value = String.valueOf(rawValue).trim().toLowerCase(Locale.ROOT);
        if (value.isBlank()) {
            return null;
        }
        if (!value.matches("[0-9a-f]{64}")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "expectedCurrentDescriptionHash must be a SHA-256 hex string");
        }
        return value;
    }

    private String normalizeTagName(Object rawValue) {
        String tagName = normalizeOptionalTagName(rawValue);
        if (tagName == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "tagName is required");
        }
        return tagName;
    }

    private String normalizeOptionalTagName(Object rawValue) {
        if (rawValue == null) {
            return null;
        }
        String tagName = String.valueOf(rawValue).trim();
        if (tagName.isEmpty()) {
            return null;
        }
        if (tagName.length() > 15) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "tagName must be 15 characters or fewer");
        }
        return tagName;
    }

    private String normalizeTagColor(Object rawValue) {
        String color = rawValue == null ? DEFAULT_TAG_COLOR : String.valueOf(rawValue).trim().toUpperCase(Locale.ROOT);
        if (!ALLOWED_TAG_COLORS.contains(color)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "tagColor is not an allowed WB tag color");
        }
        return color;
    }

    private void assertAllowed(ActionType actionType) {
        if (!ALLOWED_ACTIONS.contains(actionType)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Action type is not in the safe WB write allowlist");
        }
    }

    private String apiKeyForShop(Long shopId) {
        WbShopCredentialsEntity credentials = credentialsRepository.findById(shopId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Shop credentials not found"));
        return credentialsCryptoService.decrypt(credentials.getWbApiKeyEncrypted());
    }

    private List<WbTagDto> loadTags(String apiKey) {
        WbTagListResponse response = wbApiClient.getTags(apiKey).block();
        if (response == null) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "WB tag list request returned no response");
        }
        if (Boolean.TRUE.equals(response.getError())) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, sanitizeError(response.getErrorText(), "WB tag list request failed"));
        }
        return response.getData() == null ? List.of() : response.getData();
    }

    private void assertNoEmbeddedError(WbOperationResponse response, String fallbackMessage) {
        if (response == null) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, fallbackMessage);
        }
        if (Boolean.TRUE.equals(response.getError())) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, sanitizeError(response.getErrorText(), fallbackMessage));
        }
    }

    private Map<String, Object> auditDetails(String operation,
                                             boolean writeApplied,
                                             Map<String, Object> requestPayload,
                                             Map<String, Object> responseSummary) {
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("wbCapabilityGroup", switch (operation) {
            case "UPDATE_CARD_DESCRIPTION" -> "content-card-update";
            default -> "content-tags";
        });
        details.put("wbEndpointsUsed", switch (operation) {
            case "CREATE_SELLER_TAG" -> List.of("/content/v2/tags", "/content/v2/tag");
            case "ASSIGN_SELLER_TAG_TO_CARD" -> List.of("/content/v2/tags", "/content/v2/get/cards/list", "/content/v2/tag/nomenclature/link");
            case "UPDATE_CARD_DESCRIPTION" -> List.of("/content/v2/get/cards/list", "/content/v2/cards/update");
            case "UPDATE_SELLER_TAG" -> List.of("/content/v2/tags", "/content/v2/tag/{id}");
            case "DELETE_SELLER_TAG" -> List.of("/content/v2/tags", "/content/v2/tag/{id}");
            default -> List.of("/content/v2/tags");
        });
        details.put("writeApplied", writeApplied);
        details.put("operation", operation);
        details.put("requestPayload", requestPayload);
        details.put("responseSummary", responseSummary);
        return details;
    }

    private String sanitizeError(String errorText, String fallbackMessage) {
        if (errorText == null || errorText.isBlank()) {
            return fallbackMessage;
        }
        return errorText.length() > 400 ? errorText.substring(0, 400) : errorText;
    }

    private Long longValue(Object value) {
        if (value instanceof Number number) {
            return number.longValue();
        }
        if (value instanceof String string && !string.isBlank()) {
            try {
                return Long.parseLong(string);
            } catch (NumberFormatException ex) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "tagId must be a number");
            }
        }
        return null;
    }

    private CardTagState loadCardTagState(String apiKey, Long nmId) {
        WbCardDto card = loadCardState(apiKey, nmId);
        Set<Long> tagIds = extractTagIds(card.getTags());
        return new CardTagState(card.getNmId(), tagIds);
    }

    private WbCardDto loadCardState(String apiKey, Long nmId) {
        WbCardListResponse response = wbApiClient.getCardsList(apiKey, WbCardListRequest.builder()
                        .settings(WbCardListRequest.Settings.builder()
                                .sort(WbCardListRequest.Sort.builder()
                                        .ascending(true)
                                        .build())
                                .cursor(WbCardListRequest.Cursor.builder()
                                        .limit(100)
                                        .build())
                                .filter(WbCardListRequest.Filter.builder()
                                        .withPhoto(-1)
                                        .textSearch(String.valueOf(nmId))
                                        .build())
                                .build())
                        .build())
                .block();
        if (response == null || response.getCards() == null || response.getCards().isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "WB card lookup returned no card state for the approved nmId");
        }
        return response.getCards().stream()
                .filter(item -> Objects.equals(item.getNmId(), nmId))
                .findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_GATEWAY, "WB card lookup did not return the approved nmId"));
    }

    private CardTagState waitForCardTagState(String apiKey, Long nmId, java.util.function.Predicate<CardTagState> condition) {
        CardTagState latest = loadCardTagState(apiKey, nmId);
        if (condition.test(latest)) {
            return latest;
        }

        for (int attempt = 0; attempt < 10; attempt++) {
            sleepQuietly(2000L);
            latest = loadCardTagState(apiKey, nmId);
            if (condition.test(latest)) {
                return latest;
            }
        }

        return latest;
    }

    private WbCardDto waitForCardState(String apiKey, Long nmId, java.util.function.Predicate<WbCardDto> condition) {
        WbCardDto latest = loadCardState(apiKey, nmId);
        if (condition.test(latest)) {
            return latest;
        }
        for (int attempt = 0; attempt < 15; attempt++) {
            sleepQuietly(2000L);
            latest = loadCardState(apiKey, nmId);
            if (condition.test(latest)) {
                return latest;
            }
        }
        return latest;
    }

    private void sleepQuietly(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Interrupted while waiting for WB write verification");
        }
    }

    private Set<Long> extractTagIds(List<Map<String, Object>> tags) {
        if (tags == null || tags.isEmpty()) {
            return new LinkedHashSet<>();
        }
        return tags.stream()
                .map(this::extractTagId)
                .flatMap(Optional::stream)
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    private Optional<Long> extractTagId(Map<String, Object> tag) {
        if (tag == null || tag.isEmpty()) {
            return Optional.empty();
        }
        for (String key : List.of("id", "tagID", "tagId")) {
            Long value = longValue(tag.get(key));
            if (value != null && value > 0) {
                return Optional.of(value);
            }
        }
        return Optional.empty();
    }

    private Set<Long> parseExpectedCurrentTagIds(Object rawValue) {
        if (rawValue == null) {
            return null;
        }
        if (rawValue instanceof List<?> list) {
            LinkedHashSet<Long> ids = new LinkedHashSet<>();
            for (Object item : list) {
                Long id = longValue(item);
                if (id == null || id <= 0) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "expectedCurrentTagIds must contain positive numbers only");
                }
                ids.add(id);
            }
            return ids;
        }
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "expectedCurrentTagIds must be an array of positive numbers");
    }

    private void enforceDescriptionMicroUpdate(String beforeDescription, String afterDescription) {
        int delta = Math.abs(afterDescription.length() - beforeDescription.length());
        if (delta > 120) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "UPDATE_CARD_DESCRIPTION only allows micro-updates up to 120 characters of length change");
        }
        int shorterLength = Math.min(beforeDescription.length(), afterDescription.length());
        if (shorterLength == 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "UPDATE_CARD_DESCRIPTION requires an existing non-empty card description");
        }
        int retained = commonPrefixLength(beforeDescription, afterDescription) + commonSuffixLength(beforeDescription, afterDescription);
        retained = Math.min(retained, shorterLength);
        if ((double) retained / shorterLength < 0.80d) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "UPDATE_CARD_DESCRIPTION only allows narrow description edits, not broad rewrites");
        }
    }

    private int commonPrefixLength(String left, String right) {
        int length = Math.min(left.length(), right.length());
        int count = 0;
        while (count < length && left.charAt(count) == right.charAt(count)) {
            count++;
        }
        return count;
    }

    private int commonSuffixLength(String left, String right) {
        int leftIndex = left.length() - 1;
        int rightIndex = right.length() - 1;
        int count = 0;
        while (leftIndex >= 0 && rightIndex >= 0 && left.charAt(leftIndex) == right.charAt(rightIndex)) {
            count++;
            leftIndex--;
            rightIndex--;
        }
        return count;
    }

    private Map<String, Object> buildCardDescriptionUpdateRequest(WbCardDto liveCard, String newDescription) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("nmID", liveCard.getNmId());
        payload.put("vendorCode", requiredString(liveCard.getVendorCode(), "vendorCode"));
        payload.put("brand", liveCard.getBrand() == null ? "" : liveCard.getBrand());
        payload.put("title", requiredString(liveCard.getTitle(), "title"));
        payload.put("description", newDescription);
        if (liveCard.getDimensions() != null) {
            Map<String, Object> dimensions = new LinkedHashMap<>();
            if (liveCard.getDimensions().getLength() != null) {
                dimensions.put("length", liveCard.getDimensions().getLength());
            }
            if (liveCard.getDimensions().getWidth() != null) {
                dimensions.put("width", liveCard.getDimensions().getWidth());
            }
            if (liveCard.getDimensions().getHeight() != null) {
                dimensions.put("height", liveCard.getDimensions().getHeight());
            }
            if (liveCard.getDimensions().getWeightBrutto() != null) {
                dimensions.put("weightBrutto", liveCard.getDimensions().getWeightBrutto());
            }
            if (!dimensions.isEmpty()) {
                payload.put("dimensions", dimensions);
            }
        }
        payload.put("characteristics", normalizeCharacteristics(liveCard.getCharacteristics()));
        payload.put("sizes", normalizeSizes(liveCard.getSizes()));
        return payload;
    }

    private List<Map<String, Object>> normalizeCharacteristics(List<Map<String, Object>> characteristics) {
        if (characteristics == null || characteristics.isEmpty()) {
            return List.of();
        }
        List<Map<String, Object>> normalized = new ArrayList<>();
        for (Map<String, Object> characteristic : characteristics) {
            if (characteristic == null || characteristic.isEmpty()) {
                continue;
            }
            Long id = longValue(characteristic.get("id"));
            Object value = characteristic.get("value");
            if (id == null || value == null) {
                continue;
            }
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", id);
            item.put("value", value);
            normalized.add(item);
        }
        return normalized;
    }

    private List<Map<String, Object>> normalizeSizes(List<WbCardSizeDto> sizes) {
        if (sizes == null || sizes.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "WB card lookup returned no sizes for the approved card");
        }
        List<Map<String, Object>> normalized = new ArrayList<>();
        for (WbCardSizeDto size : sizes) {
            if (size == null || size.getSkus() == null || size.getSkus().isEmpty()) {
                continue;
            }
            Map<String, Object> item = new LinkedHashMap<>();
            if (size.getChrtId() != null) {
                item.put("chrtID", size.getChrtId());
            }
            if (size.getTechSize() != null) {
                item.put("techSize", size.getTechSize());
            }
            if (size.getWbSize() != null) {
                item.put("wbSize", size.getWbSize());
            }
            item.put("skus", size.getSkus());
            normalized.add(item);
        }
        if (normalized.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "WB card lookup returned no valid sizes for the approved card");
        }
        return normalized;
    }

    private String requiredString(String value, String fieldName) {
        String normalized = normalizeNullableText(value);
        if (normalized.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "WB card lookup returned no " + fieldName + " for the approved card");
        }
        return normalized;
    }

    String sha256Hex(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(normalizeNullableText(value).getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is not available", ex);
        }
    }

    private String normalizeNullableText(String value) {
        return value == null ? "" : value.trim();
    }

    private String preview(String value) {
        String normalized = normalizeNullableText(value);
        return normalized.length() <= 120 ? normalized : normalized.substring(0, 120);
    }

    private record CardTagState(Long nmId, Set<Long> tagIds) {
    }
}
