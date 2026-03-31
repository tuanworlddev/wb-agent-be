package com.tuandev.wb_agent_be;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tuandev.wb_agent_be.domain.dto.action.ActionPlanCreateRequest;
import com.tuandev.wb_agent_be.domain.dto.shop.ShopRequest;
import com.tuandev.wb_agent_be.domain.entity.ActionPlanStatus;
import com.tuandev.wb_agent_be.domain.entity.ActionType;
import com.tuandev.wb_agent_be.domain.entity.UserRole;
import com.tuandev.wb_agent_be.domain.entity.UserStatus;
import com.tuandev.wb_agent_be.domain.entity.WbActionPlanEntity;
import com.tuandev.wb_agent_be.domain.entity.WbCardEntity;
import com.tuandev.wb_agent_be.domain.entity.WbUserEntity;
import com.tuandev.wb_agent_be.domain.repository.WbActionPlanRepository;
import com.tuandev.wb_agent_be.domain.repository.WbCardRepository;
import com.tuandev.wb_agent_be.domain.repository.WbShopCredentialsRepository;
import com.tuandev.wb_agent_be.domain.repository.WbShopRepository;
import com.tuandev.wb_agent_be.domain.repository.WbUserRepository;
import com.tuandev.wb_agent_be.integration.wb.client.WbApiClient;
import com.tuandev.wb_agent_be.integration.wb.dto.WbCardDto;
import com.tuandev.wb_agent_be.integration.wb.dto.WbCardListRequest;
import com.tuandev.wb_agent_be.integration.wb.dto.WbTagDto;
import com.tuandev.wb_agent_be.security.JwtUtils;
import com.tuandev.wb_agent_be.service.CardsSyncService;
import com.tuandev.wb_agent_be.service.ShopService;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import javax.sql.DataSource;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:postgresql://localhost:5432/wb_agent?currentSchema=live_safe_write_verification",
        "spring.datasource.username=wb_user",
        "spring.datasource.password=wb_password",
        "spring.datasource.driver-class-name=org.postgresql.Driver",
        "spring.jpa.hibernate.ddl-auto=none",
        "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.PostgreSQLDialect",
        "spring.jpa.properties.hibernate.default_schema=live_safe_write_verification",
        "spring.flyway.enabled=true",
        "spring.flyway.default-schema=live_safe_write_verification",
        "spring.flyway.schemas=live_safe_write_verification",
        "spring.flyway.create-schemas=true",
        "sync.lock-prefix=live-safe-write",
        "sync.scheduler.initial-delay=24h",
        "wb.api.base-url=https://content-api.wildberries.ru",
        "wb.api.marketplace-base-url=https://marketplace-api.wildberries.ru",
        "wb.api.analytics-base-url=https://seller-analytics-api.wildberries.ru",
        "wb.api.timeout=30s"
})
class LiveSafeWriteActionVerificationTest {

    private static final Logger log = LoggerFactory.getLogger(LiveSafeWriteActionVerificationTest.class);
    private static final String LIVE_SCHEMA = "live_safe_write_verification";

    @Autowired
    private DataSource dataSource;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JwtUtils jwtUtils;

    @Autowired
    private WbUserRepository userRepository;

    @Autowired
    private WbShopRepository shopRepository;

    @Autowired
    private WbShopCredentialsRepository credentialsRepository;

    @Autowired
    private WbCardRepository cardRepository;

    @Autowired
    private WbActionPlanRepository actionPlanRepository;

    @Autowired
    private ShopService shopService;

    @Autowired
    private CardsSyncService cardsSyncService;

    @Autowired
    private WbApiClient wbApiClient;

    @Autowired
    private ReactiveStringRedisTemplate redisTemplate;

    @Test
    void verifySafeWriteActionsAgainstRealWbTags() throws Exception {
        String wbToken = liveWbToken();
        Assumptions.assumeTrue(wbToken != null && !wbToken.isBlank(), "WB live token is required");

        Flyway flyway = Flyway.configure()
                .dataSource(dataSource)
                .defaultSchema(LIVE_SCHEMA)
                .schemas(LIVE_SCHEMA)
                .createSchemas(true)
                .cleanDisabled(false)
                .load();
        flyway.clean();
        flyway.migrate();
        clearShopSyncLocks(1L);

        String tagName = ("AI" + UUID.randomUUID()).replace("-", "").substring(0, 14);
        String updatedTagName = (tagName + "U").substring(0, Math.min(tagName.length() + 1, 15));
        Long createdTagId = null;
        Long cardId = null;
        Long nmId = null;
        List<Long> beforeCardTagIds = List.of();
        String beforeDescription = null;
        String updatedDescription = null;

            WbUserEntity user = userRepository.save(WbUserEntity.builder()
                .email("live-safe-write-" + UUID.randomUUID() + "@test.com")
                .passwordHash("hash")
                .role(UserRole.ROLE_SELLER)
                .status(UserStatus.ACTIVE)
                .build());

        Long shopId = null;
        try {
            ShopRequest shopRequest = new ShopRequest();
            shopRequest.setName("Live Safe Write Shop " + UUID.randomUUID());
            shopRequest.setWbApiKey(wbToken);
            shopId = shopService.createShop(user.getUserId(), shopRequest).getShopId();

            String jwt = jwtUtils.generateJwtToken(user.getEmail(), user.getUserId(), user.getRole().name());

            cardsSyncService.syncCards(user.getUserId(), shopId, 10, true);
            WbCardEntity persistedCard = cardRepository.findAllByShop_ShopIdOrderByNmIdAsc(shopId).stream().findFirst().orElseThrow();
            cardId = persistedCard.getId();
            nmId = persistedCard.getNmId();
            beforeCardTagIds = currentCardTagIds(wbToken, nmId);
            beforeDescription = currentCardDescription(wbToken, nmId);
            Assumptions.assumeTrue(beforeDescription != null && !beforeDescription.isBlank(), "A live card description is required");
            updatedDescription = (beforeDescription + " Proof: seller copy tuned.").trim();
            Assumptions.assumeTrue(updatedDescription.length() <= 5000, "Live description update must stay within WB limits");

            Long createActionPlanId = createActionPlan(jwt, shopId, new ActionPlanCreateRequest(
                    ActionType.CREATE_SELLER_TAG,
                    null,
                    Map.of("tagName", tagName, "tagColor", "DEF1DD")
            ));

            JsonNode approvedCreate = approveActionPlan(jwt, shopId, createActionPlanId);
            assertEquals("EXECUTED", approvedCreate.get("status").asText());
            assertEquals(user.getUserId().intValue(), approvedCreate.get("approved_by_user_id").asInt());
            assertEquals("CREATE_SELLER_TAG", approvedCreate.get("execution_details").get("operation").asText());
            assertTrue(approvedCreate.get("execution_details").get("writeApplied").asBoolean());

            List<WbTagDto> tagsAfterCreate = currentTags(wbToken);
            WbTagDto createdTag = tagsAfterCreate.stream()
                    .filter(tag -> tagName.equals(tag.getName()))
                    .findFirst()
                    .orElseThrow();
            createdTagId = createdTag.getId();
            assertEquals("DEF1DD", createdTag.getColor());

            Long updateActionPlanId = createActionPlan(jwt, shopId, new ActionPlanCreateRequest(
                    ActionType.UPDATE_SELLER_TAG,
                    null,
                    Map.of(
                            "tagId", createdTagId,
                            "tagName", updatedTagName,
                            "tagColor", "E4EAFF",
                            "expectedCurrentName", tagName
                    )
            ));

            JsonNode approvedUpdate = approveActionPlan(jwt, shopId, updateActionPlanId);
            assertEquals("EXECUTED", approvedUpdate.get("status").asText());
            assertEquals("UPDATE_SELLER_TAG", approvedUpdate.get("execution_details").get("operation").asText());
            assertTrue(approvedUpdate.get("execution_details").get("writeApplied").asBoolean());
            assertEquals(tagName, approvedUpdate.get("execution_details").get("responseSummary").get("beforeTagName").asText());
            assertEquals(updatedTagName, approvedUpdate.get("execution_details").get("responseSummary").get("afterTagName").asText());

            List<WbTagDto> tagsAfterUpdate = currentTags(wbToken);
            Long updatedTagId = createdTagId;
            WbTagDto updatedTag = tagsAfterUpdate.stream()
                    .filter(tag -> updatedTagId.equals(tag.getId()))
                    .findFirst()
                    .orElseThrow();
            assertEquals(updatedTagName, updatedTag.getName());
            assertEquals("E4EAFF", updatedTag.getColor());

            Long assignActionPlanId = createActionPlan(jwt, shopId, new ActionPlanCreateRequest(
                    ActionType.ASSIGN_SELLER_TAG_TO_CARD,
                    cardId,
                    Map.of(
                            "tagId", createdTagId,
                            "tagName", updatedTagName,
                            "expectedCurrentTagIds", beforeCardTagIds
                    )
            ));

            JsonNode approvedAssign = approveActionPlan(jwt, shopId, assignActionPlanId);
            assertEquals("EXECUTED", approvedAssign.get("status").asText());
            assertEquals("ASSIGN_SELLER_TAG_TO_CARD", approvedAssign.get("execution_details").get("operation").asText());
            assertTrue(approvedAssign.get("execution_details").get("writeApplied").asBoolean());

            List<Long> cardTagIdsAfterAssign = currentCardTagIds(wbToken, nmId);
            assertTrue(cardTagIdsAfterAssign.contains(createdTagId));

            Long updateDescriptionActionPlanId = createActionPlan(jwt, shopId, new ActionPlanCreateRequest(
                    ActionType.UPDATE_CARD_DESCRIPTION,
                    cardId,
                    Map.of("newDescription", updatedDescription)
            ));

            JsonNode approvedDescriptionUpdate = approveActionPlan(jwt, shopId, updateDescriptionActionPlanId);
            assertEquals("EXECUTED", approvedDescriptionUpdate.get("status").asText());
            assertEquals("UPDATE_CARD_DESCRIPTION", approvedDescriptionUpdate.get("execution_details").get("operation").asText());
            assertTrue(approvedDescriptionUpdate.get("execution_details").get("writeApplied").asBoolean());
            assertEquals(updatedDescription, currentCardDescription(wbToken, nmId));

            Long revertDescriptionActionPlanId = createActionPlan(jwt, shopId, new ActionPlanCreateRequest(
                    ActionType.UPDATE_CARD_DESCRIPTION,
                    cardId,
                    Map.of(
                            "newDescription", beforeDescription,
                            "expectedCurrentDescriptionHash", sha256Hex(updatedDescription)
                    )
            ));

            JsonNode approvedDescriptionRevert = approveActionPlan(jwt, shopId, revertDescriptionActionPlanId);
            assertEquals("EXECUTED", approvedDescriptionRevert.get("status").asText());
            assertEquals("UPDATE_CARD_DESCRIPTION", approvedDescriptionRevert.get("execution_details").get("operation").asText());
            assertTrue(approvedDescriptionRevert.get("execution_details").get("writeApplied").asBoolean());
            assertEquals(beforeDescription, currentCardDescription(wbToken, nmId));

            Long deleteActionPlanId = createActionPlan(jwt, shopId, new ActionPlanCreateRequest(
                    ActionType.DELETE_SELLER_TAG,
                    null,
                    Map.of("tagId", createdTagId, "tagName", updatedTagName)
            ));

            JsonNode approvedDelete = approveActionPlan(jwt, shopId, deleteActionPlanId);
            assertEquals("EXECUTED", approvedDelete.get("status").asText());
            assertEquals("DELETE_SELLER_TAG", approvedDelete.get("execution_details").get("operation").asText());

            List<WbTagDto> tagsAfterDelete = currentTags(wbToken);
            Long deletedTagId = createdTagId;
            assertTrue(tagsAfterDelete.stream().noneMatch(tag -> tag.getId().equals(deletedTagId)));

            List<WbActionPlanEntity> plans = actionPlanRepository.findByShop_ShopId(shopId);
            assertEquals(6, plans.size());
            assertTrue(plans.stream().allMatch(plan -> plan.getStatus() == ActionPlanStatus.EXECUTED));
            assertTrue(plans.stream().allMatch(plan -> plan.getApprovedByUserId() != null));
            assertTrue(plans.stream().allMatch(plan -> plan.getExecutionDetails() != null && !plan.getExecutionDetails().isEmpty()));
            for (WbActionPlanEntity plan : plans) {
                String executionDetailsJson = objectMapper.writeValueAsString(plan.getExecutionDetails());
                assertFalse(executionDetailsJson.contains(wbToken));
            }

            log.info("LIVE_SAFE_WRITE_REQUEST_SCOPE shopId={} actions=[CREATE_SELLER_TAG,UPDATE_SELLER_TAG,ASSIGN_SELLER_TAG_TO_CARD,UPDATE_CARD_DESCRIPTION,UPDATE_CARD_DESCRIPTION,DELETE_SELLER_TAG]", shopId);
            log.info("LIVE_SAFE_WRITE_DB_STATE actionPlans={} credentials={} shops={}",
                    actionPlanRepository.count(),
                    credentialsRepository.count(),
                    shopRepository.count());
            log.info("LIVE_SAFE_WRITE_EVIDENCE createdTagId={} updatedTagName={} assignedNmId={} assignedCardId={} updatedDescriptionLength={} deletedTagId={} createStatus={} updateStatus={} assignStatus={} descriptionUpdateStatus={} descriptionRevertStatus={} deleteStatus={}",
                    createdTagId,
                    updatedTagName,
                    nmId,
                    cardId,
                    updatedDescription.length(),
                    createdTagId,
                    approvedCreate.get("status").asText(),
                    approvedUpdate.get("status").asText(),
                    approvedAssign.get("status").asText(),
                    approvedDescriptionUpdate.get("status").asText(),
                    approvedDescriptionRevert.get("status").asText(),
                    approvedDelete.get("status").asText());
        } finally {
            Long cleanupNmId = nmId;
            List<Long> restoreTagIds = beforeCardTagIds;
            String restoreDescription = beforeDescription;
            if (cleanupNmId != null && restoreDescription != null && !restoreDescription.isBlank()) {
                try {
                    WbCardDto currentCard = currentCard(wbToken, cleanupNmId);
                    if (currentCard != null && !restoreDescription.equals(currentCard.getDescription())) {
                        wbApiClient.updateCards(wbToken, List.of(Map.of(
                                "nmID", currentCard.getNmId(),
                                "vendorCode", currentCard.getVendorCode(),
                                "brand", currentCard.getBrand() == null ? "" : currentCard.getBrand(),
                                "title", currentCard.getTitle(),
                                "description", restoreDescription,
                                "characteristics", currentCard.getCharacteristics() == null ? List.of() : currentCard.getCharacteristics().stream()
                                        .filter(java.util.Objects::nonNull)
                                        .map(item -> Map.of("id", item.get("id"), "value", item.get("value")))
                                        .toList(),
                                "sizes", currentCard.getSizes() == null ? List.of() : currentCard.getSizes().stream()
                                        .map(size -> {
                                            java.util.Map<String, Object> sizePayload = new java.util.LinkedHashMap<>();
                                            if (size.getChrtId() != null) {
                                                sizePayload.put("chrtID", size.getChrtId());
                                            }
                                            if (size.getTechSize() != null) {
                                                sizePayload.put("techSize", size.getTechSize());
                                            }
                                            if (size.getWbSize() != null) {
                                                sizePayload.put("wbSize", size.getWbSize());
                                            }
                                            sizePayload.put("skus", size.getSkus());
                                            return sizePayload;
                                        })
                                        .toList()
                        ))).block();
                    }
                } catch (Exception ignored) {
                }
            }
            if (cleanupNmId != null && !restoreTagIds.isEmpty() || cleanupNmId != null && createdTagId != null) {
                try {
                    wbApiClient.updateCardTags(wbToken, com.tuandev.wb_agent_be.integration.wb.dto.WbTagLinkRequest.builder()
                            .nmId(cleanupNmId)
                            .tagIds(restoreTagIds)
                            .build()).block();
                } catch (Exception ignored) {
                }
            }
            Long cleanupTagId = createdTagId;
            if (cleanupTagId != null) {
                try {
                    if (currentTags(wbToken).stream().anyMatch(tag -> tag.getId().equals(cleanupTagId))) {
                        wbApiClient.deleteTag(wbToken, cleanupTagId).block();
                    }
                } catch (Exception ignored) {
                }
            }
            if (shopId != null) {
                clearShopSyncLocks(shopId);
            }
        }
    }

    private Long createActionPlan(String jwt, Long shopId, ActionPlanCreateRequest request) throws Exception {
        String response = mockMvc.perform(post("/api/shops/{shopId}/action-plans", shopId)
                        .header("Authorization", "Bearer " + jwt)
                        .contentType(APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();
        return objectMapper.readTree(response).get("id").asLong();
    }

    private JsonNode approveActionPlan(String jwt, Long shopId, Long actionPlanId) throws Exception {
        String response = mockMvc.perform(patch("/api/shops/{shopId}/action-plans/{actionPlanId}/approve", shopId, actionPlanId)
                        .header("Authorization", "Bearer " + jwt)
                        .contentType(APPLICATION_JSON))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        return objectMapper.readTree(response);
    }

    private List<WbTagDto> currentTags(String wbToken) {
        return wbApiClient.getTags(wbToken).blockOptional()
                .map(response -> response.getData() == null ? List.<WbTagDto>of() : response.getData())
                .orElse(List.of());
    }

    private List<WbCardDto> currentCards(String wbToken) {
        return wbApiClient.getCardsList(wbToken, WbCardListRequest.builder()
                        .settings(WbCardListRequest.Settings.builder()
                                .cursor(WbCardListRequest.Cursor.builder().limit(10).build())
                                .filter(WbCardListRequest.Filter.builder().withPhoto(-1).build())
                                .build())
                        .build())
                .blockOptional()
                .map(response -> response.getCards() == null ? List.<WbCardDto>of() : response.getCards())
                .orElse(List.of());
    }

    private List<Long> currentCardTagIds(String wbToken, Long nmId) {
        return java.util.Optional.ofNullable(currentCard(wbToken, nmId))
                .map(card -> card.getTags() == null ? List.<Long>of() : card.getTags().stream()
                        .map(tag -> tag.get("id") != null ? tag.get("id") : tag.get("tagID") != null ? tag.get("tagID") : tag.get("tagId"))
                        .filter(java.util.Objects::nonNull)
                        .map(value -> value instanceof Number number ? number.longValue() : Long.parseLong(String.valueOf(value)))
                        .toList())
                .orElse(List.of());
    }

    private String currentCardDescription(String wbToken, Long nmId) {
        return java.util.Optional.ofNullable(currentCard(wbToken, nmId))
                .map(WbCardDto::getDescription)
                .orElse(null);
    }

    private WbCardDto currentCard(String wbToken, Long nmId) {
        return wbApiClient.getCardsList(wbToken, WbCardListRequest.builder()
                        .settings(WbCardListRequest.Settings.builder()
                                .sort(WbCardListRequest.Sort.builder().ascending(true).build())
                                .cursor(WbCardListRequest.Cursor.builder().limit(100).build())
                                .filter(WbCardListRequest.Filter.builder().withPhoto(-1).textSearch(String.valueOf(nmId)).build())
                                .build())
                        .build())
                .blockOptional()
                .map(response -> response.getCards() == null ? List.<WbCardDto>of() : response.getCards())
                .orElse(List.of())
                .stream()
                .filter(card -> nmId.equals(card.getNmId()))
                .findFirst()
                .orElse(null);
    }

    private void clearShopSyncLocks(Long shopId) {
        if (redisTemplate == null) {
            return;
        }
        List<String> keys = List.of(
                "live-safe-write:shop:" + shopId + ":cards",
                "live-safe-write:shop:" + shopId + ":stocks",
                "live-safe-write:shop:" + shopId + ":analytics",
                "live-safe-write:monitoring:" + shopId
        );
        redisTemplate.delete(keys.toArray(String[]::new)).block();
    }

    private String liveWbToken() {
        String explicit = System.getenv("WB_LIVE_API_KEY");
        if (explicit != null && !explicit.isBlank()) {
            return explicit.trim();
        }
        String fallback = System.getenv("WB_API_KEY");
        return fallback == null || fallback.isBlank() ? null : fallback.trim();
    }

    private String sha256Hex(String value) {
        try {
            java.security.MessageDigest digest = java.security.MessageDigest.getInstance("SHA-256");
            return java.util.HexFormat.of().formatHex(digest.digest((value == null ? "" : value.trim()).getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        } catch (java.security.NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }
}
