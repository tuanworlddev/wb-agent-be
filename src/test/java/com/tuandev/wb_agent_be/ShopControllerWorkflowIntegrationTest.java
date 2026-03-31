package com.tuandev.wb_agent_be;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tuandev.wb_agent_be.domain.dto.shop.ShopRequest;
import com.tuandev.wb_agent_be.domain.dto.shop.ShopResponse;
import com.tuandev.wb_agent_be.domain.entity.UserRole;
import com.tuandev.wb_agent_be.domain.entity.UserStatus;
import com.tuandev.wb_agent_be.domain.entity.WbUserEntity;
import com.tuandev.wb_agent_be.security.JwtUtils;
import com.tuandev.wb_agent_be.service.DurableWorkflowLauncherService;
import com.tuandev.wb_agent_be.service.ShopService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class ShopControllerWorkflowIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JwtUtils jwtUtils;

    @Autowired
    private com.tuandev.wb_agent_be.domain.repository.WbUserRepository userRepository;

    @MockitoBean
    private DurableWorkflowLauncherService durableWorkflowLauncherService;

    @MockitoBean
    private ShopService shopService;

    private String sellerJwt;

    @BeforeEach
    void setUp() {
        userRepository.deleteAll();
        WbUserEntity seller = userRepository.save(WbUserEntity.builder()
                .email("workflow-controller@test.com")
                .passwordHash("hash")
                .role(UserRole.ROLE_SELLER)
                .status(UserStatus.ACTIVE)
                .build());
        sellerJwt = jwtUtils.generateJwtToken(seller.getEmail(), seller.getUserId(), seller.getRole().name());
    }

    @Test
    void createShopLaunchesBootstrapWorkflow() throws Exception {
        when(shopService.createShop(anyLong(), any(ShopRequest.class)))
                .thenReturn(new ShopResponse(77L, "Workflow Shop", "ACTIVE"));

        ShopRequest request = new ShopRequest();
        request.setName("Workflow Shop");
        request.setWbApiKey("test-api-key");

        mockMvc.perform(post("/api/shops")
                        .header("Authorization", "Bearer " + sellerJwt)
                        .contentType(APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated());

        verify(durableWorkflowLauncherService).launchShopBootstrapWorkflow(eq(77L), anyLong());
    }
}
