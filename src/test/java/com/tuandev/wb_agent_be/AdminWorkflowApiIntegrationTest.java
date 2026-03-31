package com.tuandev.wb_agent_be;

import com.tuandev.wb_agent_be.domain.entity.UserRole;
import com.tuandev.wb_agent_be.domain.entity.UserStatus;
import com.tuandev.wb_agent_be.domain.entity.WbUserEntity;
import com.tuandev.wb_agent_be.domain.entity.WbWorkflowInstanceEntity;
import com.tuandev.wb_agent_be.domain.entity.WorkflowBusinessKeyType;
import com.tuandev.wb_agent_be.domain.entity.WorkflowInstanceStatus;
import com.tuandev.wb_agent_be.domain.entity.WorkflowType;
import com.tuandev.wb_agent_be.domain.repository.WbWorkflowInstanceRepository;
import com.tuandev.wb_agent_be.security.JwtUtils;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import java.time.OffsetDateTime;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class AdminWorkflowApiIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtUtils jwtUtils;

    @Autowired
    private com.tuandev.wb_agent_be.domain.repository.WbUserRepository userRepository;

    @Autowired
    private WbWorkflowInstanceRepository workflowInstanceRepository;

    private String adminJwt;
    private String sellerJwt;

    @BeforeEach
    void setUp() {
        workflowInstanceRepository.deleteAll();
        userRepository.deleteAll();

        WbUserEntity admin = userRepository.save(WbUserEntity.builder()
                .email("workflow-admin@test.com")
                .passwordHash("hash")
                .role(UserRole.ROLE_ADMIN)
                .status(UserStatus.ACTIVE)
                .build());
        WbUserEntity seller = userRepository.save(WbUserEntity.builder()
                .email("workflow-seller@test.com")
                .passwordHash("hash")
                .role(UserRole.ROLE_SELLER)
                .status(UserStatus.ACTIVE)
                .build());

        adminJwt = jwtUtils.generateJwtToken(admin.getEmail(), admin.getUserId(), admin.getRole().name());
        sellerJwt = jwtUtils.generateJwtToken(seller.getEmail(), seller.getUserId(), seller.getRole().name());

        WbWorkflowInstanceEntity instance = new WbWorkflowInstanceEntity();
        instance.setWorkflowType(WorkflowType.SHOP_BOOTSTRAP);
        instance.setBusinessKeyType(WorkflowBusinessKeyType.SHOP);
        instance.setBusinessKeyValue("42");
        instance.setWorkflowId("shop-bootstrap-42");
        instance.setRunId("run-42");
        instance.setStatus(WorkflowInstanceStatus.RUNNING);
        instance.setCurrentStep("runStocksSyncIfNeeded");
        instance.setStartedAt(OffsetDateTime.parse("2026-03-30T10:00:00Z"));
        instance.setUpdatedAt(OffsetDateTime.parse("2026-03-30T10:05:00Z"));
        workflowInstanceRepository.save(instance);
    }

    @Test
    void adminCanInspectWorkflowStatus() throws Exception {
        mockMvc.perform(get("/api/admin/workflows/shop-bootstrap/{shopId}", 42L)
                        .header("Authorization", "Bearer " + adminJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.workflowId").value("shop-bootstrap-42"))
                .andExpect(jsonPath("$.status").value("RUNNING"))
                .andExpect(jsonPath("$.currentStep").value("runStocksSyncIfNeeded"));
    }

    @Test
    void adminCanInspectMonitoringAndResearchWorkflowStatus() throws Exception {
        WbWorkflowInstanceEntity monitoring = new WbWorkflowInstanceEntity();
        monitoring.setWorkflowType(WorkflowType.MONITORING_CYCLE);
        monitoring.setBusinessKeyType(WorkflowBusinessKeyType.SHOP);
        monitoring.setBusinessKeyValue("42");
        monitoring.setWorkflowId("monitoring-cycle-42-1");
        monitoring.setRunId("monitor-run");
        monitoring.setStatus(WorkflowInstanceStatus.COMPLETED);
        monitoring.setCurrentStep("markMonitoringCycleComplete");
        monitoring.setStartedAt(OffsetDateTime.parse("2026-03-30T10:00:00Z"));
        monitoring.setUpdatedAt(OffsetDateTime.parse("2026-03-30T10:05:00Z"));
        monitoring.setCompletedAt(OffsetDateTime.parse("2026-03-30T10:05:00Z"));
        workflowInstanceRepository.save(monitoring);

        WbWorkflowInstanceEntity research = new WbWorkflowInstanceEntity();
        research.setWorkflowType(WorkflowType.RESEARCH_SOURCE_REFRESH);
        research.setBusinessKeyType(WorkflowBusinessKeyType.RESEARCH_SOURCE);
        research.setBusinessKeyValue("9");
        research.setWorkflowId("research-source-refresh-9-1");
        research.setRunId("research-run");
        research.setStatus(WorkflowInstanceStatus.RUNNING);
        research.setCurrentStep("ingestSource");
        research.setStartedAt(OffsetDateTime.parse("2026-03-30T10:00:00Z"));
        research.setUpdatedAt(OffsetDateTime.parse("2026-03-30T10:01:00Z"));
        workflowInstanceRepository.save(research);

        WbWorkflowInstanceEntity delayedOutcome = new WbWorkflowInstanceEntity();
        delayedOutcome.setWorkflowType(WorkflowType.DELAYED_OUTCOME_REEVALUATION);
        delayedOutcome.setBusinessKeyType(WorkflowBusinessKeyType.ACTION_OUTCOME);
        delayedOutcome.setBusinessKeyValue("15");
        delayedOutcome.setWorkflowId("delayed-outcome-reevaluation-15");
        delayedOutcome.setRunId("outcome-run");
        delayedOutcome.setStatus(WorkflowInstanceStatus.RUNNING);
        delayedOutcome.setCurrentStep("waitingForReevaluationWindow");
        delayedOutcome.setStartedAt(OffsetDateTime.parse("2026-03-30T10:00:00Z"));
        delayedOutcome.setUpdatedAt(OffsetDateTime.parse("2026-03-30T10:01:00Z"));
        workflowInstanceRepository.save(delayedOutcome);

        mockMvc.perform(get("/api/admin/workflows/monitoring-cycle/{shopId}", 42L)
                        .header("Authorization", "Bearer " + adminJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.workflowType").value("MONITORING_CYCLE"))
                .andExpect(jsonPath("$.status").value("COMPLETED"));

        mockMvc.perform(get("/api/admin/workflows/research-source-refresh/{sourceId}", 9L)
                        .header("Authorization", "Bearer " + adminJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.workflowType").value("RESEARCH_SOURCE_REFRESH"))
                .andExpect(jsonPath("$.currentStep").value("ingestSource"));

        mockMvc.perform(get("/api/admin/workflows/delayed-outcome-reevaluation/{outcomeId}", 15L)
                        .header("Authorization", "Bearer " + adminJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.workflowType").value("DELAYED_OUTCOME_REEVALUATION"))
                .andExpect(jsonPath("$.currentStep").value("waitingForReevaluationWindow"));
    }

    @Test
    void sellerCannotInspectWorkflowStatus() throws Exception {
        mockMvc.perform(get("/api/admin/workflows/shop-bootstrap/{shopId}", 42L)
                        .header("Authorization", "Bearer " + sellerJwt))
                .andExpect(status().isForbidden());
    }
}
