package com.tuandev.wb_agent_be;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tuandev.wb_agent_be.domain.entity.ControlPlaneConfigKey;
import com.tuandev.wb_agent_be.domain.entity.UserRole;
import com.tuandev.wb_agent_be.domain.entity.UserStatus;
import com.tuandev.wb_agent_be.domain.entity.WbUserEntity;
import com.tuandev.wb_agent_be.domain.entity.WorkflowBusinessKeyType;
import com.tuandev.wb_agent_be.domain.entity.WorkflowInstanceStatus;
import com.tuandev.wb_agent_be.domain.entity.WorkflowType;
import com.tuandev.wb_agent_be.domain.repository.WbControlPlaneConfigRepository;
import com.tuandev.wb_agent_be.domain.repository.WbResearchChunkRepository;
import com.tuandev.wb_agent_be.domain.repository.WbResearchDocumentRepository;
import com.tuandev.wb_agent_be.domain.repository.WbResearchSourceRepository;
import com.tuandev.wb_agent_be.domain.repository.WbUserRepository;
import com.tuandev.wb_agent_be.domain.repository.WbWorkflowInstanceRepository;
import com.tuandev.wb_agent_be.security.JwtUtils;
import com.tuandev.wb_agent_be.service.DurableWorkflowLauncherService;
import org.awaitility.Awaitility;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import javax.sql.DataSource;
import java.sql.Connection;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:postgresql://localhost:5432/wb_agent?currentSchema=live_workflow_expansion_verification",
        "spring.datasource.username=wb_user",
        "spring.datasource.password=wb_password",
        "spring.datasource.driver-class-name=org.postgresql.Driver",
        "spring.datasource.hikari.maximum-pool-size=2",
        "spring.datasource.hikari.minimum-idle=0",
        "spring.jpa.hibernate.ddl-auto=none",
        "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.PostgreSQLDialect",
        "spring.jpa.properties.hibernate.default_schema=live_workflow_expansion_verification",
        "spring.flyway.enabled=true",
        "spring.flyway.default-schema=live_workflow_expansion_verification",
        "spring.flyway.schemas=live_workflow_expansion_verification",
        "spring.flyway.create-schemas=true",
        "workflows.temporal.enabled=true",
        "workflows.temporal.target=localhost:7233",
        "workflows.temporal.namespace=default",
        "workflows.temporal.bootstrap-task-queue=wb-shop-bootstrap-live",
        "workflows.temporal.monitoring-task-queue=wb-monitoring-live",
        "workflows.temporal.research-refresh-task-queue=wb-research-refresh-live",
        "workflows.temporal.worker-auto-start=true",
        "research.ingestion.scheduler-initial-delay=24h",
        "research.ingestion.scheduler-fixed-delay=24h"
})
class LiveWorkflowExpansionVerificationTest {

    private static final Logger log = LoggerFactory.getLogger(LiveWorkflowExpansionVerificationTest.class);
    private static final String LIVE_SCHEMA = "live_workflow_expansion_verification";

    @Autowired
    private DataSource dataSource;
    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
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
    private WbWorkflowInstanceRepository workflowInstanceRepository;
    @Autowired
    private DurableWorkflowLauncherService durableWorkflowLauncherService;
    @Autowired
    private JwtUtils jwtUtils;

    @Test
    void verifyResearchRefreshWorkflowRunsDurablyEndToEnd() throws Exception {
        Assumptions.assumeTrue(canOpenDatabaseConnection(), "PostgreSQL client capacity unavailable for live workflow expansion verification");

        Flyway flyway = Flyway.configure()
                .dataSource(dataSource)
                .defaultSchema(LIVE_SCHEMA)
                .schemas(LIVE_SCHEMA)
                .createSchemas(true)
                .cleanDisabled(false)
                .load();
        try {
            flyway.clean();
            flyway.migrate();
        } catch (Exception ex) {
            Assumptions.assumeFalse(isTooManyClients(ex), "PostgreSQL client capacity unavailable for live workflow expansion verification");
            throw ex;
        }

        chunkRepository.deleteAll();
        documentRepository.deleteAll();
        sourceRepository.deleteAll();
        controlPlaneConfigRepository.deleteAll();
        workflowInstanceRepository.deleteAll();
        userRepository.deleteAll();

        WbUserEntity admin = userRepository.save(WbUserEntity.builder()
                .email("live-workflow-admin-" + UUID.randomUUID() + "@test.com")
                .passwordHash("hash")
                .role(UserRole.ROLE_ADMIN)
                .status(UserStatus.ACTIVE)
                .build());
        String adminJwt = jwtUtils.generateJwtToken(admin.getEmail(), admin.getUserId(), admin.getRole().name());

        updateControlPlanePolicy(adminJwt, ControlPlaneConfigKey.ALLOWED_RESEARCH_SOURCES, objectMapper.readTree("[\"INTERNAL_DOCUMENT\"]"));
        updateControlPlaneFeatureFlag(adminJwt, ControlPlaneConfigKey.FEATURE_RESEARCH_INGESTION, objectMapper.readTree("true"));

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
        assertTrue(durableWorkflowLauncherService.launchResearchSourceRefreshWorkflow(sourceId, "live-verification"));

        Awaitility.await()
                .atMost(Duration.ofSeconds(30))
                .pollInterval(Duration.ofSeconds(2))
                .untilAsserted(() -> {
                    var workflow = workflowInstanceRepository
                            .findByWorkflowTypeAndBusinessKeyTypeAndBusinessKeyValue(
                                    WorkflowType.RESEARCH_SOURCE_REFRESH,
                                    WorkflowBusinessKeyType.RESEARCH_SOURCE,
                                    String.valueOf(sourceId)
                            )
                            .orElseThrow();
                    assertTrue(workflow.getStatus() == WorkflowInstanceStatus.STARTING
                            || workflow.getStatus() == WorkflowInstanceStatus.RUNNING
                            || workflow.getStatus() == WorkflowInstanceStatus.COMPLETED);
                });

        Awaitility.await()
                .atMost(Duration.ofSeconds(60))
                .pollInterval(Duration.ofSeconds(2))
                .untilAsserted(() -> {
                    var workflow = workflowInstanceRepository
                            .findByWorkflowTypeAndBusinessKeyTypeAndBusinessKeyValue(
                                    WorkflowType.RESEARCH_SOURCE_REFRESH,
                                    WorkflowBusinessKeyType.RESEARCH_SOURCE,
                                    String.valueOf(sourceId)
                            )
                            .orElseThrow();
                    assertEquals(WorkflowInstanceStatus.COMPLETED, workflow.getStatus());
                    assertEquals("markResearchSourceRefreshComplete", workflow.getCurrentStep());
                    assertTrue(sourceRepository.findById(sourceId).orElseThrow().getIndexedAt() != null);
                    assertTrue(documentRepository.count() == 1L);
                    assertTrue(chunkRepository.count() > 0L);
                });

        String workflowJson = mockMvc.perform(get("/api/admin/workflows/research-source-refresh/{sourceId}", sourceId)
                        .header("Authorization", "Bearer " + adminJwt))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        JsonNode workflowStatus = objectMapper.readTree(workflowJson);
        assertEquals("RESEARCH_SOURCE_REFRESH", workflowStatus.get("workflowType").asText());
        assertEquals("COMPLETED", workflowStatus.get("status").asText());

        log.info("LIVE_WORKFLOW_EXPANSION_EVIDENCE workflowType={} sourceId={} status={} chunks={} checksum={}",
                workflowStatus.get("workflowType").asText(),
                sourceId,
                workflowStatus.get("status").asText(),
                chunkRepository.count(),
                sourceRepository.findById(sourceId).orElseThrow().getLastContentChecksum());
    }

    private void updateControlPlanePolicy(String adminJwt, ControlPlaneConfigKey key, JsonNode value) throws Exception {
        mockMvc.perform(put("/api/admin/control-plane/policies/{key}", key)
                        .header("Authorization", "Bearer " + adminJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("value", value, "enabled", true))))
                .andExpect(status().isOk());
    }

    private void updateControlPlaneFeatureFlag(String adminJwt, ControlPlaneConfigKey key, JsonNode value) throws Exception {
        mockMvc.perform(put("/api/admin/control-plane/feature-flags/{key}", key)
                        .header("Authorization", "Bearer " + adminJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("value", value, "enabled", true))))
                .andExpect(status().isOk());
    }

    private boolean canOpenDatabaseConnection() {
        try (Connection ignored = dataSource.getConnection()) {
            return true;
        } catch (Exception ex) {
            log.warn("Skipping live workflow expansion verification because the database is at client capacity: {}", ex.getMessage());
            return false;
        }
    }

    private boolean isTooManyClients(Throwable throwable) {
        Throwable current = throwable;
        while (current != null) {
            String message = current.getMessage();
            if (message != null && message.toLowerCase().contains("too many clients")) {
                log.warn("Skipping live workflow expansion verification because Flyway could not obtain a database connection: {}", message);
                return true;
            }
            current = current.getCause();
        }
        return false;
    }
}
