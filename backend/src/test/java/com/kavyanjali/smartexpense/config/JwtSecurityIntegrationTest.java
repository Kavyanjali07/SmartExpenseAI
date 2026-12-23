package com.kavyanjali.smartexpense.config;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.kavyanjali.smartexpense.model.Role;
import com.kavyanjali.smartexpense.model.User;
import com.kavyanjali.smartexpense.model.UserSession;
import com.kavyanjali.smartexpense.repository.UserRepository;
import com.kavyanjali.smartexpense.repository.UserSessionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.Base64;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * End-to-end security integration tests exercising the real Spring Security filter chain,
 * JwtAuthenticationFilter, JwtUtil, AuthService, UserSessionService, CustomUserDetailsService,
 * and H2 persistence (no mocked authentication or security filters).
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("dev")
@TestPropertySource(properties = "spring.h2.console.enabled=false")
class JwtSecurityIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private UserSessionRepository userSessionRepository;

    @BeforeEach
    void cleanDatabase() {
        userSessionRepository.deleteAll();
        userRepository.deleteAll();
    }

    @Test
    void requestWithoutJwt_returns401ErrorResponseJson() throws Exception {
        mockMvc.perform(get("/users/profile"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.timestamp").exists())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.error").value("Unauthorized"))
                .andExpect(jsonPath("$.message").value("Unauthorized"))
                .andExpect(jsonPath("$.path").value("/users/profile"));
    }

    @Test
    void requestWithInvalidJwt_returns401ErrorResponseJson() throws Exception {
        mockMvc.perform(get("/users/profile")
                        .header("Authorization", "Bearer not.a.valid.jwt"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.timestamp").exists())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.error").value("Unauthorized"))
                .andExpect(jsonPath("$.message").value("Unauthorized"))
                .andExpect(jsonPath("$.path").value("/users/profile"));
    }

    @Test
    void revokedSession_returns401OnSubsequentRequest() throws Exception {
        registerUser("alice", "alice@example.com", "Password123", "Alice User");
        String token = loginAndExtractToken("alice", "Password123");

        // Token works before logout
        mockMvc.perform(get("/users/profile")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());

        // Real logout revokes DB session
        mockMvc.perform(post("/auth/logout")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());

        // Same JWT is rejected once session is revoked
        mockMvc.perform(get("/users/profile")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.timestamp").exists())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.error").value("Unauthorized"))
                .andExpect(jsonPath("$.message").value("Unauthorized"))
                .andExpect(jsonPath("$.path").value("/users/profile"));
    }

    @Test
    void expiredSession_returns401OnSubsequentRequest() throws Exception {
        registerUser("bob", "bob@example.com", "Password123", "Bob User");
        String token = loginAndExtractToken("bob", "Password123");

        String tokenHash = sha256Base64(token);
        UserSession session = userSessionRepository.findByTokenHash(tokenHash).orElseThrow();
        session.setExpiresAt(LocalDateTime.now().minusMinutes(5));
        userSessionRepository.save(session);

        mockMvc.perform(get("/users/profile")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.error").value("Unauthorized"))
                .andExpect(jsonPath("$.message").value("Unauthorized"))
                .andExpect(jsonPath("$.path").value("/users/profile"));
    }

    @Test
    void validUserJwt_canAccessProtectedEndpointsButNotAdminEndpoint() throws Exception {
        registerUser("carol", "carol@example.com", "Password123", "Carol User");
        String token = loginAndExtractToken("carol", "Password123");

        mockMvc.perform(get("/users/profile")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("carol"));

        mockMvc.perform(get("/expenses")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());

        mockMvc.perform(get("/admin/active-users")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.timestamp").exists())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.error").value("Forbidden"))
                .andExpect(jsonPath("$.message").value("Forbidden"))
                .andExpect(jsonPath("$.message", not(containsString("Exception"))))
                .andExpect(jsonPath("$.path").value("/admin/active-users"));
    }

    @Test
    void validAdminJwt_canAccessAdminEndpoint_andDemotionTakesEffectImmediately() throws Exception {
        registerUser("opsadmin", "opsadmin@example.com", "Password123", "Ops Admin");

        // Explicitly promote account in DB (registration never grants ADMIN)
        User admin = userRepository.findByUsername("opsadmin").orElseThrow();
        admin.setRole(Role.ADMIN);
        userRepository.save(admin);

        String token = loginAndExtractToken("opsadmin", "Password123");

        // Admin can access /admin/active-users
        mockMvc.perform(get("/admin/active-users")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].username").value("opsadmin"))
                .andExpect(jsonPath("$[0].activeSessionCount").value(1));

        // Demote user back to Role.USER in DB
        admin.setRole(Role.USER);
        userRepository.save(admin);

        // Next request with the same still-valid JWT is immediately denied with 403
        mockMvc.perform(get("/admin/active-users")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.timestamp").exists())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.error").value("Forbidden"))
                .andExpect(jsonPath("$.message").value("Forbidden"))
                .andExpect(jsonPath("$.path").value("/admin/active-users"));
    }

    private void registerUser(String username, String email, String password, String fullName) throws Exception {
        String body = objectMapper.writeValueAsString(java.util.Map.of(
                "username", username,
                "email", email,
                "password", password,
                "fullName", fullName
        ));

        mockMvc.perform(post("/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.username").value(username));
    }

    private String loginAndExtractToken(String username, String password) throws Exception {
        String body = objectMapper.writeValueAsString(java.util.Map.of(
                "username", username,
                "password", password
        ));

        MvcResult result = mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        return json.get("token").asText();
    }

    private String sha256Base64(String token) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        byte[] hash = digest.digest(token.getBytes(StandardCharsets.UTF_8));
        return Base64.getEncoder().encodeToString(hash);
    }
}

