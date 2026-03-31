package com.tuandev.wb_agent_be;

import com.fasterxml.jackson.databind.ObjectMapper;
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
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;

import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@TestPropertySource(properties = "research.ingestion.internal-document-root=src/test/resources/research")
class ResearchIngestionApiIntegrationTest {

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
                .email("admin-research@test.com")
                .passwordHash("hash")
                .role(UserRole.ROLE_ADMIN)
                .status(UserStatus.ACTIVE)
                .build());
        WbUserEntity seller = userRepository.save(WbUserEntity.builder()
                .email("seller-research@test.com")
                .passwordHash("hash")
                .role(UserRole.ROLE_SELLER)
                .status(UserStatus.ACTIVE)
                .build());

        adminJwt = jwtUtils.generateJwtToken(admin.getEmail(), admin.getUserId(), admin.getRole().name());
        sellerJwt = jwtUtils.generateJwtToken(seller.getEmail(), seller.getUserId(), seller.getRole().name());
    }

    @Test
    void adminCanManageSourcesAndSellerIsForbidden() throws Exception {
        String body = objectMapper.writeValueAsString(Map.of(
                "source_type", "INTERNAL_DOCUMENT",
                "source_reference", "internal-runbook.md",
                "title", "Internal runbook",
                "enabled", true
        ));

        String response = mockMvc.perform(post("/api/admin/research-sources")
                        .header("Authorization", "Bearer " + adminJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.source_type", is("INTERNAL_DOCUMENT")))
                .andExpect(jsonPath("$.source_reference", is("internal-runbook.md")))
                .andReturn()
                .getResponse()
                .getContentAsString();

        Long sourceId = objectMapper.readTree(response).get("id").asLong();

        mockMvc.perform(post("/api/admin/research-sources/{id}/ingest", sourceId)
                        .header("Authorization", "Bearer " + adminJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ingestion_status", is("INDEXED")))
                .andExpect(jsonPath("$.chunk_count").isNumber());

        mockMvc.perform(get("/api/admin/research-sources")
                        .header("Authorization", "Bearer " + adminJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].ingestion_status").exists());

        mockMvc.perform(delete("/api/admin/research-sources/{id}", sourceId)
                        .header("Authorization", "Bearer " + adminJwt))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/admin/research-sources/{id}", sourceId)
                        .header("Authorization", "Bearer " + adminJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled", is(false)))
                .andExpect(jsonPath("$.ingestion_status", is("DISABLED")));

        mockMvc.perform(get("/api/admin/research-sources")
                        .header("Authorization", "Bearer " + sellerJwt))
                .andExpect(status().isForbidden());
    }
}
