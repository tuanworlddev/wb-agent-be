package com.tuandev.wb_agent_be;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tuandev.wb_agent_be.domain.dto.auth.LoginRequest;
import com.tuandev.wb_agent_be.domain.dto.auth.RegisterRequest;
import com.tuandev.wb_agent_be.domain.dto.shop.ShopRequest;
import com.tuandev.wb_agent_be.domain.entity.UserRole;
import com.tuandev.wb_agent_be.domain.entity.UserStatus;
import com.tuandev.wb_agent_be.domain.entity.WbActivationTokenEntity;
import com.tuandev.wb_agent_be.domain.entity.WbUserEntity;
import com.tuandev.wb_agent_be.domain.repository.WbActivationTokenRepository;
import com.tuandev.wb_agent_be.domain.repository.WbUserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.notNullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AuthIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Autowired
    private WbUserRepository userRepository;

    @Autowired
    private WbActivationTokenRepository tokenRepository;

    @BeforeEach
    void setUp() {
        tokenRepository.deleteAll();
        userRepository.deleteAll();
    }

    @Test
    void register_shouldCreatePendingUserAndReturnToken() throws Exception {
        RegisterRequest request = new RegisterRequest();
        request.setEmail("seller@test.com");
        request.setPassword("password123");

        mockMvc.perform(post("/api/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.message", containsString("Activation token:")));

        WbUserEntity user = userRepository.findByEmail("seller@test.com").orElseThrow();
        assert UserStatus.PENDING.equals(user.getStatus());
        assert UserRole.ROLE_SELLER.equals(user.getRole());
    }

    @Test
    void register_shouldReturn409_whenEmailAlreadyExists() throws Exception {
        RegisterRequest request = new RegisterRequest();
        request.setEmail("dup@test.com");
        request.setPassword("pass123");

        // Register twice
        mockMvc.perform(post("/api/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isConflict());
    }

    @Test
    void activate_shouldSetUserActive_whenTokenValid() throws Exception {
        // Register first
        RegisterRequest regRequest = new RegisterRequest();
        regRequest.setEmail("toactivate@test.com");
        regRequest.setPassword("pass123");

        MvcResult result = mockMvc.perform(post("/api/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(regRequest)))
                .andReturn();

        // Extract token from response
        String body = result.getResponse().getContentAsString();
        String token = body.substring(body.lastIndexOf(":") + 2, body.length() - 2);

        mockMvc.perform(get("/api/auth/activate")
                .param("token", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message", containsString("activated")));

        WbUserEntity user = userRepository.findByEmail("toactivate@test.com").orElseThrow();
        assert UserStatus.ACTIVE.equals(user.getStatus());
    }

    @Test
    void activate_shouldReturn404_whenTokenNotFound() throws Exception {
        mockMvc.perform(get("/api/auth/activate")
                .param("token", UUID.randomUUID().toString()))
                .andExpect(status().isNotFound());
    }

    @Test
    void login_shouldReturnJwt_whenCredentialsValid() throws Exception {
        // Register + Activate user
        RegisterRequest regRequest = new RegisterRequest();
        regRequest.setEmail("logintest@test.com");
        regRequest.setPassword("pass123");

        MvcResult regResult = mockMvc.perform(post("/api/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(regRequest)))
                .andReturn();

        String regBody = regResult.getResponse().getContentAsString();
        String token = regBody.substring(regBody.lastIndexOf(":") + 2, regBody.length() - 2);

        mockMvc.perform(get("/api/auth/activate").param("token", token));

        // Login
        LoginRequest loginRequest = new LoginRequest();
        loginRequest.setEmail("logintest@test.com");
        loginRequest.setPassword("pass123");

        mockMvc.perform(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(loginRequest)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token", notNullValue()));
    }

    @Test
    void login_shouldReturn403_whenUserNotActivated() throws Exception {
        RegisterRequest regRequest = new RegisterRequest();
        regRequest.setEmail("notactivated@test.com");
        regRequest.setPassword("pass123");

        mockMvc.perform(post("/api/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(regRequest)));

        LoginRequest loginRequest = new LoginRequest();
        loginRequest.setEmail("notactivated@test.com");
        loginRequest.setPassword("pass123");

        mockMvc.perform(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(loginRequest)))
                .andExpect(status().isForbidden());
    }

    @Test
    void securedEndpoint_shouldReturn401_withoutJwt() throws Exception {
        ShopRequest shopRequest = new ShopRequest();
        shopRequest.setName("My Shop");
        shopRequest.setWbApiKey("some-key");

        mockMvc.perform(post("/api/shops")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(shopRequest)))
                .andExpect(status().isUnauthorized());
    }
}
