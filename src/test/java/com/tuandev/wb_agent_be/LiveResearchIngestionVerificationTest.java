package com.tuandev.wb_agent_be;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tuandev.wb_agent_be.domain.entity.ControlPlaneConfigKey;
import com.tuandev.wb_agent_be.domain.entity.UserRole;
import com.tuandev.wb_agent_be.domain.entity.UserStatus;
import com.tuandev.wb_agent_be.domain.entity.WbUserEntity;
import com.tuandev.wb_agent_be.domain.repository.WbControlPlaneConfigRepository;
import com.tuandev.wb_agent_be.domain.repository.WbResearchChunkRepository;
import com.tuandev.wb_agent_be.domain.repository.WbResearchDocumentRepository;
import com.tuandev.wb_agent_be.domain.repository.WbResearchSourceRepository;
import com.tuandev.wb_agent_be.domain.repository.WbUserRepository;
import com.tuandev.wb_agent_be.security.JwtUtils;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class LiveResearchIngestionVerificationTest {

    private static final Logger log = LoggerFactory.getLogger(LiveResearchIngestionVerificationTest.class);

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private WbUserRepository userRepository;
    @Autowired
    private WbResearchSourceRepository sourceRepository;
    @Autowired
    private WbResearchDocumentRepository documentRepository;
    @Autowired
    private WbResearchChunkRepository chunkRepository;
    @Autowired
    private WbControlPlaneConfigRepository controlPlaneConfigRepository;
    @Autowired
    private JwtUtils jwtUtils;
    @Autowired
    private ObjectMapper objectMapper;

    private String adminJwt;
    private String sellerJwt;

    @BeforeEach
    void setUp() {
        chunkRepository.deleteAll();
        documentRepository.deleteAll();
        sourceRepository.deleteAll();
        controlPlaneConfigRepository.deleteAll();
        userRepository.deleteAll();

        WbUserEntity admin = userRepository.save(WbUserEntity.builder()
                .email("live-admin-research@test.com")
                .passwordHash("hash")
                .role(UserRole.ROLE_ADMIN)
                .status(UserStatus.ACTIVE)
                .build());
        WbUserEntity seller = userRepository.save(WbUserEntity.builder()
                .email("live-seller-research@test.com")
                .passwordHash("hash")
                .role(UserRole.ROLE_SELLER)
                .status(UserStatus.ACTIVE)
                .build());

        adminJwt = jwtUtils.generateJwtToken(admin.getEmail(), admin.getUserId(), admin.getRole().name());
        sellerJwt = jwtUtils.generateJwtToken(seller.getEmail(), seller.getUserId(), seller.getRole().name());
    }

    @Test
    void approvedInternalDocumentIngestion_isEndToEndAndDuplicateSafe() throws Exception {
        updateControlPlanePolicy(ControlPlaneConfigKey.ALLOWED_RESEARCH_SOURCES, objectMapper.readTree("[\"INTERNAL_DOCUMENT\"]"));
        updateControlPlaneFeatureFlag(ControlPlaneConfigKey.FEATURE_RESEARCH_INGESTION, objectMapper.readTree("true"));

        String createResponse = mockMvc.perform(post("/api/admin/research-sources")
                        .header("Authorization", "Bearer " + adminJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "source_type", "INTERNAL_DOCUMENT",
                                "source_reference", "ROADMAP.md",
                                "title", "Platform roadmap",
                                "enabled", true
                        ))))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();

        Long sourceId = objectMapper.readTree(createResponse).get("id").asLong();

        String firstIngest = mockMvc.perform(post("/api/admin/research-sources/{id}/ingest", sourceId)
                        .header("Authorization", "Bearer " + adminJwt))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();

        String secondIngest = mockMvc.perform(post("/api/admin/research-sources/{id}/ingest", sourceId)
                        .header("Authorization", "Bearer " + adminJwt))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();

        JsonNode firstJson = objectMapper.readTree(firstIngest);
        JsonNode secondJson = objectMapper.readTree(secondIngest);

        assertEquals("INDEXED", firstJson.get("ingestion_status").asText());
        assertEquals("UNCHANGED", secondJson.get("ingestion_status").asText());
        assertEquals(firstJson.get("last_content_checksum").asText(), secondJson.get("last_content_checksum").asText());
        assertTrue(secondJson.get("chunk_count").asLong() > 0);

        mockMvc.perform(post("/api/admin/research-sources")
                        .header("Authorization", "Bearer " + adminJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "source_type", "WB_OFFICIAL_DOC",
                                "source_reference", "https://dev.wildberries.ru/docs/openapi/api-information",
                                "title", "WB docs",
                                "enabled", true
                        ))))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/admin/research-sources")
                        .header("Authorization", "Bearer " + sellerJwt))
                .andExpect(status().isForbidden());

        assertEquals(1L, sourceRepository.count());
        assertEquals(1L, documentRepository.count());
        assertTrue(chunkRepository.count() > 0);

        log.info("LIVE_RESEARCH_INGESTION_EVIDENCE sourceId={} status={} duplicateSafe=true chunks={} checksum={}",
                sourceId,
                secondJson.get("ingestion_status").asText(),
                secondJson.get("chunk_count").asLong(),
                secondJson.get("last_content_checksum").asText());
    }

    private void updateControlPlanePolicy(ControlPlaneConfigKey key, JsonNode value) throws Exception {
        mockMvc.perform(put("/api/admin/control-plane/policies/{key}", key)
                        .header("Authorization", "Bearer " + adminJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("value", value, "enabled", true))))
                .andExpect(status().isOk());
    }

    private void updateControlPlaneFeatureFlag(ControlPlaneConfigKey key, JsonNode value) throws Exception {
        mockMvc.perform(put("/api/admin/control-plane/feature-flags/{key}", key)
                        .header("Authorization", "Bearer " + adminJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("value", value, "enabled", true))))
                .andExpect(status().isOk());
    }
}
