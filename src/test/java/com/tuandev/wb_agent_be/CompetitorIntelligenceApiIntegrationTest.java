package com.tuandev.wb_agent_be;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tuandev.wb_agent_be.domain.dto.competitor.CompetitorTargetCreateRequest;
import com.tuandev.wb_agent_be.domain.entity.CompetitorPricePosition;
import com.tuandev.wb_agent_be.domain.entity.CompetitorStrength;
import com.tuandev.wb_agent_be.domain.entity.ControlPlaneConfigKey;
import com.tuandev.wb_agent_be.domain.entity.ControlPlaneScope;
import com.tuandev.wb_agent_be.domain.entity.ControlPlaneValueType;
import com.tuandev.wb_agent_be.domain.entity.ResearchIngestionStatus;
import com.tuandev.wb_agent_be.domain.entity.ResearchSourceType;
import com.tuandev.wb_agent_be.domain.entity.ShopStatus;
import com.tuandev.wb_agent_be.domain.entity.UserRole;
import com.tuandev.wb_agent_be.domain.entity.UserStatus;
import com.tuandev.wb_agent_be.domain.entity.WbCardEntity;
import com.tuandev.wb_agent_be.domain.entity.WbCompetitorInsightEntity;
import com.tuandev.wb_agent_be.domain.entity.WbCompetitorSnapshotEntity;
import com.tuandev.wb_agent_be.domain.entity.WbCompetitorTargetEntity;
import com.tuandev.wb_agent_be.domain.entity.WbControlPlaneConfigEntity;
import com.tuandev.wb_agent_be.domain.entity.WbResearchChunkEntity;
import com.tuandev.wb_agent_be.domain.entity.WbResearchDocumentEntity;
import com.tuandev.wb_agent_be.domain.entity.WbResearchSourceEntity;
import com.tuandev.wb_agent_be.domain.entity.WbShopEntity;
import com.tuandev.wb_agent_be.domain.entity.WbUserEntity;
import com.tuandev.wb_agent_be.domain.repository.WbCardRepository;
import com.tuandev.wb_agent_be.domain.repository.WbCompetitorInsightRepository;
import com.tuandev.wb_agent_be.domain.repository.WbCompetitorSnapshotRepository;
import com.tuandev.wb_agent_be.domain.repository.WbCompetitorTargetRepository;
import com.tuandev.wb_agent_be.domain.repository.WbControlPlaneConfigRepository;
import com.tuandev.wb_agent_be.domain.repository.WbResearchChunkRepository;
import com.tuandev.wb_agent_be.domain.repository.WbResearchDocumentRepository;
import com.tuandev.wb_agent_be.domain.repository.WbResearchSourceRepository;
import com.tuandev.wb_agent_be.domain.repository.WbShopRepository;
import com.tuandev.wb_agent_be.domain.repository.WbUserRepository;
import com.tuandev.wb_agent_be.security.JwtUtils;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Map;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class CompetitorIntelligenceApiIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private WbUserRepository userRepository;

    @Autowired
    private WbShopRepository shopRepository;

    @Autowired
    private WbCardRepository cardRepository;

    @Autowired
    private WbCompetitorTargetRepository targetRepository;

    @Autowired
    private WbCompetitorSnapshotRepository snapshotRepository;

    @Autowired
    private WbCompetitorInsightRepository insightRepository;

    @Autowired
    private WbControlPlaneConfigRepository controlPlaneConfigRepository;

    @Autowired
    private WbResearchSourceRepository researchSourceRepository;

    @Autowired
    private WbResearchDocumentRepository researchDocumentRepository;

    @Autowired
    private WbResearchChunkRepository researchChunkRepository;

    @Autowired
    private JwtUtils jwtUtils;

    @MockitoBean
    private com.tuandev.wb_agent_be.integration.wb.client.WbPublicCompetitorClient publicCompetitorClient;

    private String jwt;
    private Long shopId;
    private WbShopEntity shop;
    private WbCardEntity sellerCard;

    @BeforeEach
    void setUp() {
        insightRepository.deleteAll();
        snapshotRepository.deleteAll();
        targetRepository.deleteAll();
        researchChunkRepository.deleteAll();
        researchDocumentRepository.deleteAll();
        researchSourceRepository.deleteAll();
        controlPlaneConfigRepository.deleteAll();
        cardRepository.deleteAll();
        shopRepository.deleteAll();
        userRepository.deleteAll();

        WbUserEntity user = userRepository.save(WbUserEntity.builder()
                .email("competitor-api@test.com")
                .passwordHash("hash")
                .role(UserRole.ROLE_SELLER)
                .status(UserStatus.ACTIVE)
                .build());
        jwt = jwtUtils.generateJwtToken(user.getEmail(), user.getUserId(), user.getRole().name());

        shop = shopRepository.save(WbShopEntity.builder()
                .user(user)
                .name("Competitor Shop")
                .status(ShopStatus.ACTIVE)
                .build());
        shopId = shop.getShopId();

        sellerCard = new WbCardEntity();
        sellerCard.setShop(shop);
        sellerCard.setNmId(81001L);
        sellerCard.setImtId(91001L);
        sellerCard.setTitle("Seller Coat");
        sellerCard.setDescription("Warm coat with long description");
        sellerCard.setIsActive(true);
        sellerCard.setPhotos(java.util.List.of(java.util.Map.of("big", "1"), java.util.Map.of("big", "2")));
        sellerCard.setCharacteristics(java.util.List.of(java.util.Map.of("n", "color")));
        sellerCard = cardRepository.save(sellerCard);
    }

    @Test
    void createListAndDeleteCompetitorTargetsWithoutDuplicates() throws Exception {
        CompetitorTargetCreateRequest request = new CompetitorTargetCreateRequest(
                sellerCard.getId(),
                null,
                91002L,
                "https://www.wildberries.ru/catalog/91002/detail.aspx",
                "coat competitor",
                "Coats"
        );

        mockMvc.perform(post("/api/shops/{shopId}/competitor-targets", shopId)
                        .header("Authorization", "Bearer " + jwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.seller_card_id", is(sellerCard.getId().intValue())))
                .andExpect(jsonPath("$.competitor_nm_id", is(91002)));

        mockMvc.perform(post("/api/shops/{shopId}/competitor-targets", shopId)
                        .header("Authorization", "Bearer " + jwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/shops/{shopId}/competitor-targets", shopId)
                        .header("Authorization", "Bearer " + jwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].keyword_label", is("coat competitor")));

        WbCompetitorTargetEntity target = targetRepository.findAllByShop_ShopIdOrderByUpdatedAtDesc(shopId).getFirst();
        snapshotRepository.deleteAll();
        targetRepository.flush();

        mockMvc.perform(delete("/api/shops/{shopId}/competitor-targets/{targetId}", shopId, target.getId())
                        .header("Authorization", "Bearer " + jwt))
                .andExpect(status().isNoContent());

        assertEquals(0, targetRepository.count());
        verifyNoInteractions(publicCompetitorClient);
    }

    @Test
    void competitorInsights_filtersAndSortsPersistedRows() throws Exception {
        WbCompetitorTargetEntity target = new WbCompetitorTargetEntity();
        target.setShop(shop);
        target.setSellerCard(sellerCard);
        target.setSellerNmId(sellerCard.getNmId());
        target.setCompetitorNmId(91002L);
        target.setCompetitorUrl("https://www.wildberries.ru/catalog/91002/detail.aspx");
        target.setKeywordLabel("coat competitor");
        target.setIsActive(true);
        target.setCreatedAt(OffsetDateTime.parse("2026-03-30T05:00:00Z"));
        target.setUpdatedAt(OffsetDateTime.parse("2026-03-30T05:00:00Z"));
        target = targetRepository.save(target);

        WbCompetitorSnapshotEntity snapshot = new WbCompetitorSnapshotEntity();
        snapshot.setShop(shop);
        snapshot.setSellerCard(sellerCard);
        snapshot.setSellerNmId(sellerCard.getNmId());
        snapshot.setCompetitorTarget(target);
        snapshot.setCompetitorNmId(target.getCompetitorNmId());
        snapshot.setTitle("Competitor Coat");
        snapshot.setPrice(new BigDecimal("2399.00"));
        snapshot.setRating(new BigDecimal("4.90"));
        snapshot.setReviewCount(180);
        snapshot.setImageCount(7);
        snapshot.setAttributeRichness(5);
        snapshot.setObservedAt(OffsetDateTime.now());
        snapshot.setCreatedAt(OffsetDateTime.now());
        snapshot.setUpdatedAt(OffsetDateTime.now());
        snapshotRepository.save(snapshot);

        WbCompetitorInsightEntity premium = insight("Premium Coat", 81001L, 88, CompetitorPricePosition.PREMIUM, CompetitorStrength.WEAKER);
        WbCompetitorInsightEntity parity = insight("Parity Coat", 81002L, 35, CompetitorPricePosition.PARITY, CompetitorStrength.PARITY);
        insightRepository.saveAll(java.util.List.of(premium, parity));

        mockMvc.perform(get("/api/shops/{shopId}/competitor-insights", shopId)
                        .header("Authorization", "Bearer " + jwt)
                        .param("minScore", "40")
                        .param("pricePosition", "PREMIUM")
                        .param("contentStrength", "WEAKER")
                        .param("sort", "SCORE_DESC"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()", is(1)))
                .andExpect(jsonPath("$.items[0].product_title", is("Premium Coat")))
                .andExpect(jsonPath("$.items[0].price_position", is("PREMIUM")))
                .andExpect(jsonPath("$.items[0].content_strength", is("WEAKER")))
                .andExpect(jsonPath("$.total_elements", is(1)));
    }

    @Test
    void competitorInsights_exposeResearchUsageMetadataAndFilterDisallowedSources() throws Exception {
        seedResearchPolicy();
        seedResearchChunk(
                ResearchSourceType.INTERNAL_DOCUMENT,
                "competitor-guidance.md",
                "Competitor guidance",
                "competitor listing quality content richness image richness review strength price positioning improve listing depth"
        );
        seedResearchChunk(
                ResearchSourceType.APPROVED_MARKET_REFERENCE,
                "https://example.com/blocked-market-reference",
                "Blocked market note",
                "competitor listing quality content richness image richness review strength price positioning improve listing depth"
        );

        WbCompetitorInsightEntity insight = new WbCompetitorInsightEntity();
        insight.setShop(shop);
        insight.setCard(sellerCard);
        insight.setNmId(sellerCard.getNmId());
        insight.setProductTitle("Premium Coat");
        insight.setScore(82);
        insight.setPricePosition(CompetitorPricePosition.PREMIUM);
        insight.setContentStrength(CompetitorStrength.WEAKER);
        insight.setImageStrength(CompetitorStrength.WEAKER);
        insight.setReviewStrength(CompetitorStrength.PARITY);
        insight.setGapSummary("Gap summary. Approved internal guidance reinforced competitor improvements.");
        insight.setSuggestedImprovements("Improve content and image coverage.");
        insight.setSupportingSignals(Map.of(
                "researchRuntimePath", "COMPETITOR_REASONING",
                "usedResearchSourceTypes", java.util.List.of("INTERNAL_DOCUMENT"),
                "usedResearchSources", java.util.List.of(Map.of(
                        "source_type", "INTERNAL_DOCUMENT",
                        "title", "Competitor guidance"
                )),
                "researchInfluenceSummary", "Approved internal guidance from Competitor guidance was applied.",
                "researchChunkCount", 1
        ));
        insight.setCreatedAt(OffsetDateTime.parse("2026-03-30T06:10:00Z"));
        insight.setUpdatedAt(OffsetDateTime.parse("2026-03-30T06:10:00Z"));
        insightRepository.save(insight);

        String responseJson = mockMvc.perform(get("/api/shops/{shopId}/competitor-insights", shopId)
                        .header("Authorization", "Bearer " + jwt)
                        .param("sort", "SCORE_DESC"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].supporting_signals.researchRuntimePath", is("COMPETITOR_REASONING")))
                .andExpect(jsonPath("$.items[0].supporting_signals.usedResearchSourceTypes[0]", is("INTERNAL_DOCUMENT")))
                .andExpect(jsonPath("$.items[0].supporting_signals.usedResearchSources[0].source_type", is("INTERNAL_DOCUMENT")))
                .andReturn()
                .getResponse()
                .getContentAsString();

        assertFalse(responseJson.contains("Blocked market note"));
    }

    private WbCompetitorInsightEntity insight(String title,
                                              Long nmId,
                                              int score,
                                              CompetitorPricePosition pricePosition,
                                              CompetitorStrength contentStrength) {
        WbCompetitorInsightEntity entity = new WbCompetitorInsightEntity();
        entity.setShop(shop);
        entity.setCard(sellerCard);
        entity.setNmId(nmId);
        entity.setProductTitle(title);
        entity.setScore(score);
        entity.setPricePosition(pricePosition);
        entity.setContentStrength(contentStrength);
        entity.setImageStrength(CompetitorStrength.PARITY);
        entity.setReviewStrength(CompetitorStrength.PARITY);
        entity.setGapSummary("gap");
        entity.setSuggestedImprovements("improve");
        entity.setSupportingSignals(java.util.Map.of("competitorCount", 1));
        entity.setCreatedAt(OffsetDateTime.parse("2026-03-30T05:00:00Z"));
        entity.setUpdatedAt(OffsetDateTime.parse("2026-03-30T05:10:00Z"));
        return entity;
    }

    private void seedResearchPolicy() {
        saveControlPlaneBoolean(ControlPlaneConfigKey.FEATURE_RESEARCH_INGESTION, true);
        saveControlPlaneStringList(ControlPlaneConfigKey.ALLOWED_RESEARCH_SOURCES, "[\"INTERNAL_DOCUMENT\"]");
    }

    private void saveControlPlaneBoolean(ControlPlaneConfigKey key, boolean value) {
        WbControlPlaneConfigEntity entity = new WbControlPlaneConfigEntity();
        entity.setConfigGroup(key.group());
        entity.setConfigKey(key);
        entity.setValueType(ControlPlaneValueType.BOOLEAN);
        entity.setScope(ControlPlaneScope.GLOBAL);
        entity.setEnabled(true);
        entity.setBooleanValue(value);
        entity.setUpdatedByUserId(1L);
        entity.setUpdatedAt(OffsetDateTime.parse("2026-03-30T09:00:00Z"));
        controlPlaneConfigRepository.save(entity);
    }

    private void saveControlPlaneStringList(ControlPlaneConfigKey key, String jsonValue) {
        WbControlPlaneConfigEntity entity = new WbControlPlaneConfigEntity();
        entity.setConfigGroup(key.group());
        entity.setConfigKey(key);
        entity.setValueType(ControlPlaneValueType.STRING_LIST);
        entity.setScope(ControlPlaneScope.GLOBAL);
        entity.setEnabled(true);
        entity.setJsonValue(jsonValue);
        entity.setUpdatedByUserId(1L);
        entity.setUpdatedAt(OffsetDateTime.parse("2026-03-30T09:00:00Z"));
        controlPlaneConfigRepository.save(entity);
    }

    private void seedResearchChunk(ResearchSourceType sourceType,
                                   String sourceReference,
                                   String title,
                                   String chunkText) {
        OffsetDateTime now = OffsetDateTime.parse("2026-03-30T10:00:00Z");
        WbResearchSourceEntity source = new WbResearchSourceEntity();
        source.setSourceType(sourceType);
        source.setSourceReference(sourceReference);
        source.setTitle(title);
        source.setEnabled(true);
        source.setIngestionStatus(ResearchIngestionStatus.INDEXED);
        source.setLastContentChecksum(title + "-checksum");
        source.setContentVersion(1L);
        source.setFetchedAt(now);
        source.setIndexedAt(now);
        source.setNormalizedMetadata(Map.of("title", title));
        source.setCreatedByUserId(1L);
        source.setUpdatedByUserId(1L);
        source.setCreatedAt(now);
        source.setUpdatedAt(now.plusMinutes(sourceType == ResearchSourceType.APPROVED_MARKET_REFERENCE ? 1 : 0));
        source = researchSourceRepository.save(source);

        WbResearchDocumentEntity document = new WbResearchDocumentEntity();
        document.setSource(source);
        document.setContentChecksum(title + "-checksum");
        document.setContentVersion(1L);
        document.setParsedText(chunkText);
        document.setNormalizedMetadata(Map.of("title", title));
        document.setIndexedAt(now);
        document.setCreatedAt(now);
        document.setUpdatedAt(now);
        document = researchDocumentRepository.save(document);

        WbResearchChunkEntity chunk = new WbResearchChunkEntity();
        chunk.setSource(source);
        chunk.setDocument(document);
        chunk.setChunkIndex(0);
        chunk.setContentChecksum(title + "-checksum");
        chunk.setChunkText(chunkText);
        chunk.setNormalizedMetadata(Map.of("title", title));
        chunk.setCreatedAt(now);
        chunk.setUpdatedAt(now);
        researchChunkRepository.save(chunk);
    }
}
