package com.tuandev.wb_agent_be.service;

import com.tuandev.wb_agent_be.domain.entity.ActionType;
import com.tuandev.wb_agent_be.domain.entity.ShopStatus;
import com.tuandev.wb_agent_be.domain.entity.WbActionPlanEntity;
import com.tuandev.wb_agent_be.domain.entity.WbShopCredentialsEntity;
import com.tuandev.wb_agent_be.domain.entity.WbShopEntity;
import com.tuandev.wb_agent_be.domain.repository.WbShopCredentialsRepository;
import com.tuandev.wb_agent_be.integration.wb.client.WbApiClient;
import com.tuandev.wb_agent_be.integration.wb.dto.WbCardDto;
import com.tuandev.wb_agent_be.integration.wb.dto.WbCardListResponse;
import com.tuandev.wb_agent_be.integration.wb.dto.WbOperationResponse;
import com.tuandev.wb_agent_be.integration.wb.dto.WbTagLinkRequest;
import com.tuandev.wb_agent_be.integration.wb.dto.WbTagDto;
import com.tuandev.wb_agent_be.integration.wb.dto.WbTagListResponse;
import com.tuandev.wb_agent_be.integration.wb.dto.WbTagMutationRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Mono;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SafeWriteActionServiceTest {

    @Mock
    private WbShopCredentialsRepository credentialsRepository;

    @Mock
    private WbCredentialsCryptoService credentialsCryptoService;

    @Mock
    private WbApiClient wbApiClient;

    private SafeWriteActionService service;
    private WbActionPlanEntity actionPlan;

    @BeforeEach
    void setUp() {
        service = new SafeWriteActionService(credentialsRepository, credentialsCryptoService, wbApiClient);

        WbShopEntity shop = WbShopEntity.builder()
                .shopId(7L)
                .name("Write Shop")
                .status(ShopStatus.ACTIVE)
                .build();

        actionPlan = new WbActionPlanEntity();
        actionPlan.setShop(shop);
        actionPlan.setApprovedAt(OffsetDateTime.parse("2026-03-30T08:00:00Z"));
        actionPlan.setProposedPayload(Map.of("tagName", "Restock", "tagColor", "DEF1DD"));

        WbShopCredentialsEntity credentials = WbShopCredentialsEntity.builder()
                .shop(shop)
                .wbApiKeyEncrypted("encrypted")
                .wbApiKeyMasked("mask")
                .build();
        credentialsEntity = credentials;
    }

    private WbShopCredentialsEntity credentialsEntity;

    @Test
    void validateAndNormalize_rejectsInvalidTagColor() {
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.validateAndNormalize(ActionType.CREATE_SELLER_TAG, Map.of("tagName", "Restock", "tagColor", "FFFFFF")));

        assertEquals(400, ex.getStatusCode().value());
    }

    @Test
    void executeApprovedWriteAction_createsTagAndReturnsAudit() {
        actionPlan.setActionType(ActionType.CREATE_SELLER_TAG);
        stubCredentials();

        WbTagListResponse before = new WbTagListResponse();
        before.setData(List.of());
        WbTagListResponse after = new WbTagListResponse();
        after.setData(List.of(tag(91L, "Restock", "DEF1DD")));
        when(wbApiClient.getTags("wb-token")).thenReturn(Mono.just(before), Mono.just(after));

        WbOperationResponse createResponse = new WbOperationResponse();
        createResponse.setError(false);
        when(wbApiClient.createTag(eq("wb-token"), any(WbTagMutationRequest.class))).thenReturn(Mono.just(createResponse));

        Map<String, Object> audit = service.executeApprovedWriteAction(actionPlan);

        assertEquals("CREATE_SELLER_TAG", audit.get("operation"));
        assertEquals(Boolean.TRUE, audit.get("writeApplied"));
        ArgumentCaptor<WbTagMutationRequest> captor = ArgumentCaptor.forClass(WbTagMutationRequest.class);
        verify(wbApiClient).createTag(eq("wb-token"), captor.capture());
        assertEquals("Restock", captor.getValue().getName());
        assertEquals("DEF1DD", captor.getValue().getColor());
    }

    @Test
    void executeApprovedWriteAction_deletesTagAndReturnsAudit() {
        actionPlan.setActionType(ActionType.DELETE_SELLER_TAG);
        actionPlan.setProposedPayload(Map.of("tagId", 91L, "tagName", "Restock"));
        stubCredentials();

        WbTagListResponse before = new WbTagListResponse();
        before.setData(List.of(tag(91L, "Restock", "DEF1DD")));
        WbTagListResponse after = new WbTagListResponse();
        after.setData(List.of());
        when(wbApiClient.getTags("wb-token")).thenReturn(Mono.just(before), Mono.just(after));

        WbOperationResponse deleteResponse = new WbOperationResponse();
        deleteResponse.setError(false);
        when(wbApiClient.deleteTag("wb-token", 91L)).thenReturn(Mono.just(deleteResponse));

        Map<String, Object> audit = service.executeApprovedWriteAction(actionPlan);

        assertEquals("DELETE_SELLER_TAG", audit.get("operation"));
        assertEquals(Boolean.TRUE, audit.get("writeApplied"));
        verify(wbApiClient).deleteTag("wb-token", 91L);
    }

    @Test
    void validateAndNormalize_requiresPositiveTagIdForUpdate() {
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.validateAndNormalize(ActionType.UPDATE_SELLER_TAG, Map.of("tagId", 0, "tagName", "Restock", "tagColor", "DEF1DD")));

        assertEquals(400, ex.getStatusCode().value());
    }

    @Test
    void validateAndNormalize_requiresPositiveCardAndNmIdForAssignTagToCard() {
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.validateAndNormalize(ActionType.ASSIGN_SELLER_TAG_TO_CARD, Map.of("cardId", 0, "nmId", 0, "tagId", 91L)));

        assertEquals(400, ex.getStatusCode().value());
    }

    @Test
    void validateAndNormalize_rejectsBroadCardDescriptionRewrite() {
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.validateAndNormalize(ActionType.UPDATE_CARD_DESCRIPTION, Map.of(
                        "cardId", 501L,
                        "nmId", 777L,
                        "newDescription", "Updated description",
                        "expectedCurrentDescriptionHash", "invalid"
                )));

        assertEquals(400, ex.getStatusCode().value());
    }

    @Test
    void executeApprovedWriteAction_assignsSellerTagToCardAndReturnsBeforeAfterAudit() {
        actionPlan.setActionType(ActionType.ASSIGN_SELLER_TAG_TO_CARD);
        actionPlan.setProposedPayload(Map.of(
                "cardId", 501L,
                "nmId", 777L,
                "tagId", 91L,
                "tagName", "Restock",
                "expectedCurrentTagIds", List.of(12L)
        ));
        stubCredentials();

        WbTagListResponse availableTags = new WbTagListResponse();
        availableTags.setData(List.of(tag(91L, "Restock", "DEF1DD")));
        when(wbApiClient.getTags("wb-token")).thenReturn(Mono.just(availableTags));

        when(wbApiClient.getCardsList(eq("wb-token"), any()))
                .thenReturn(Mono.just(cardList(777L, List.of(12L))), Mono.just(cardList(777L, List.of(12L, 91L))));

        WbOperationResponse linkResponse = new WbOperationResponse();
        linkResponse.setError(false);
        when(wbApiClient.updateCardTags(eq("wb-token"), any(WbTagLinkRequest.class))).thenReturn(Mono.just(linkResponse));

        Map<String, Object> audit = service.executeApprovedWriteAction(actionPlan);

        assertEquals("ASSIGN_SELLER_TAG_TO_CARD", audit.get("operation"));
        assertEquals(Boolean.TRUE, audit.get("writeApplied"));
        @SuppressWarnings("unchecked")
        Map<String, Object> responseSummary = (Map<String, Object>) audit.get("responseSummary");
        assertEquals(List.of(12L), responseSummary.get("beforeTagIds"));
        assertEquals(List.of(12L, 91L), responseSummary.get("afterTagIds"));

        ArgumentCaptor<WbTagLinkRequest> captor = ArgumentCaptor.forClass(WbTagLinkRequest.class);
        verify(wbApiClient).updateCardTags(eq("wb-token"), captor.capture());
        assertEquals(777L, captor.getValue().getNmId());
        assertEquals(List.of(12L, 91L), captor.getValue().getTagIds());
    }

    @Test
    void executeApprovedWriteAction_updatesTagAndReturnsBeforeAfterAudit() {
        actionPlan.setActionType(ActionType.UPDATE_SELLER_TAG);
        actionPlan.setProposedPayload(Map.of(
                "tagId", 91L,
                "tagName", "Restock Updated",
                "tagColor", "E4EAFF",
                "expectedCurrentName", "Restock"
        ));
        stubCredentials();

        WbTagListResponse before = new WbTagListResponse();
        before.setData(List.of(tag(91L, "Restock", "DEF1DD")));
        WbTagListResponse after = new WbTagListResponse();
        after.setData(List.of(tag(91L, "Restock Updated", "E4EAFF")));
        when(wbApiClient.getTags("wb-token")).thenReturn(Mono.just(before), Mono.just(after));

        WbOperationResponse updateResponse = new WbOperationResponse();
        updateResponse.setError(false);
        when(wbApiClient.updateTag(eq("wb-token"), eq(91L), any(WbTagMutationRequest.class))).thenReturn(Mono.just(updateResponse));

        Map<String, Object> audit = service.executeApprovedWriteAction(actionPlan);

        assertEquals("UPDATE_SELLER_TAG", audit.get("operation"));
        assertEquals(Boolean.TRUE, audit.get("writeApplied"));
        @SuppressWarnings("unchecked")
        Map<String, Object> responseSummary = (Map<String, Object>) audit.get("responseSummary");
        assertEquals("Restock", responseSummary.get("beforeTagName"));
        assertEquals("Restock Updated", responseSummary.get("afterTagName"));
        verify(wbApiClient).updateTag(eq("wb-token"), eq(91L), any(WbTagMutationRequest.class));
    }

    @Test
    void executeApprovedWriteAction_updatesCardDescriptionAndReturnsBeforeAfterAudit() {
        actionPlan.setActionType(ActionType.UPDATE_CARD_DESCRIPTION);
        actionPlan.setProposedPayload(Map.of(
                "cardId", 501L,
                "nmId", 777L,
                "newDescription", "Original description with better conversion proof.",
                "expectedCurrentDescriptionHash", service.sha256Hex("Original description.")
        ));
        stubCredentials();

        when(wbApiClient.getCardsList(eq("wb-token"), any()))
                .thenReturn(
                        Mono.just(cardListWithDescription(777L, "Original description.", List.of(12L))),
                        Mono.just(cardListWithDescription(777L, "Original description with better conversion proof.", List.of(12L)))
                );

        WbOperationResponse updateResponse = new WbOperationResponse();
        updateResponse.setError(false);
        when(wbApiClient.updateCards(eq("wb-token"), any())).thenReturn(Mono.just(updateResponse));

        Map<String, Object> audit = service.executeApprovedWriteAction(actionPlan);

        assertEquals("UPDATE_CARD_DESCRIPTION", audit.get("operation"));
        assertEquals(Boolean.TRUE, audit.get("writeApplied"));
        @SuppressWarnings("unchecked")
        Map<String, Object> responseSummary = (Map<String, Object>) audit.get("responseSummary");
        assertEquals(21, responseSummary.get("beforeDescriptionLength"));
        assertEquals(50, responseSummary.get("afterDescriptionLength"));

        ArgumentCaptor<List<Map<String, Object>>> captor = ArgumentCaptor.forClass(List.class);
        verify(wbApiClient).updateCards(eq("wb-token"), captor.capture());
        assertEquals(777L, captor.getValue().getFirst().get("nmID"));
        assertEquals("Original description with better conversion proof.", captor.getValue().getFirst().get("description"));
    }

    @Test
    void executeApprovedWriteAction_requiresExplicitApproval() {
        actionPlan.setActionType(ActionType.CREATE_SELLER_TAG);
        actionPlan.setApprovedAt(null);

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.executeApprovedWriteAction(actionPlan));

        assertEquals(409, ex.getStatusCode().value());
    }

    @Test
    void executeApprovedWriteAction_failsWhenDeleteTargetMissing() {
        actionPlan.setActionType(ActionType.DELETE_SELLER_TAG);
        actionPlan.setProposedPayload(Map.of("tagId", 91L));
        stubCredentials();

        WbTagListResponse before = new WbTagListResponse();
        before.setData(List.of());
        when(wbApiClient.getTags("wb-token")).thenReturn(Mono.just(before));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.executeApprovedWriteAction(actionPlan));

        assertEquals(409, ex.getStatusCode().value());
    }

    private WbTagDto tag(Long id, String name, String color) {
        WbTagDto dto = new WbTagDto();
        dto.setId(id);
        dto.setName(name);
        dto.setColor(color);
        return dto;
    }

    private WbCardListResponse cardList(Long nmId, List<Long> tagIds) {
        WbCardDto card = new WbCardDto();
        card.setNmId(nmId);
        card.setTags(tagIds.stream().map(id -> Map.<String, Object>of("id", id)).toList());

        WbCardListResponse response = new WbCardListResponse();
        response.setCards(List.of(card));
        return response;
    }

    private WbCardListResponse cardListWithDescription(Long nmId, String description, List<Long> tagIds) {
        WbCardDto card = new WbCardDto();
        card.setNmId(nmId);
        card.setVendorCode("VC-" + nmId);
        card.setBrand("Brand");
        card.setTitle("Title");
        card.setDescription(description);
        card.setCharacteristics(List.of(Map.of("id", 12L, "value", List.of("value"))));
        com.tuandev.wb_agent_be.integration.wb.dto.WbCardSizeDto size = new com.tuandev.wb_agent_be.integration.wb.dto.WbCardSizeDto();
        size.setChrtId(101L);
        size.setTechSize("ONE SIZE");
        size.setWbSize("ONE SIZE");
        size.setSkus(List.of("sku-1"));
        card.setSizes(List.of(size));
        card.setTags(tagIds.stream().map(id -> Map.<String, Object>of("id", id)).toList());

        WbCardListResponse response = new WbCardListResponse();
        response.setCards(List.of(card));
        return response;
    }

    private void stubCredentials() {
        when(credentialsRepository.findById(7L)).thenReturn(Optional.of(credentialsEntity));
        when(credentialsCryptoService.decrypt("encrypted")).thenReturn("wb-token");
    }
}
