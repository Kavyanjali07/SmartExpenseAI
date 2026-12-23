package com.kavyanjali.smartexpense.config;

import com.kavyanjali.smartexpense.controller.AdminSessionController;
import com.kavyanjali.smartexpense.controller.AuthController;
import com.kavyanjali.smartexpense.controller.BudgetController;
import com.kavyanjali.smartexpense.controller.HealthController;
import com.kavyanjali.smartexpense.dto.ActiveUserSessionResponse;
import com.kavyanjali.smartexpense.dto.LoginResponse;
import com.kavyanjali.smartexpense.service.AuthService;
import com.kavyanjali.smartexpense.service.BudgetService;
import com.kavyanjali.smartexpense.service.CustomUserDetailsService;
import com.kavyanjali.smartexpense.service.UserService;
import com.kavyanjali.smartexpense.service.UserSessionService;
import com.kavyanjali.smartexpense.util.JwtUtil;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.User;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = {
        AdminSessionController.class,
        AuthController.class,
        HealthController.class,
        BudgetController.class
})
@Import({SecurityConfig.class, JwtAuthenticationFilter.class})
@TestPropertySource(properties = "spring.h2.console.enabled=false")
class SecurityConfigTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private JwtUtil jwtUtil;

    @MockBean
    private CustomUserDetailsService userDetailsService;

    @MockBean
    private UserSessionService userSessionService;

    @MockBean
    private AuthService authService;

    @MockBean
    private UserService userService;

    @MockBean
    private BudgetService budgetService;

    @Test
    void adminActiveUsers_unauthenticatedReturns401() throws Exception {
        mockMvc.perform(get("/admin/active-users"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.timestamp").exists())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.error").value("Unauthorized"))
                .andExpect(jsonPath("$.message").value("Unauthorized"))
                .andExpect(jsonPath("$.path").value("/admin/active-users"));
    }

    @Test
    void adminActiveUsers_ordinaryUserReturns403() throws Exception {
        when(jwtUtil.validateToken("user-token")).thenReturn(true);
        when(userSessionService.isSessionActive("user-token")).thenReturn(true);
        when(jwtUtil.extractUsername("user-token")).thenReturn("alice");
        when(userDetailsService.loadUserByUsername("alice"))
                .thenReturn(new User(
                        "alice",
                        "encoded",
                        List.of(new SimpleGrantedAuthority("ROLE_USER"))
                ));

        mockMvc.perform(get("/admin/active-users")
                        .header("Authorization", "Bearer user-token"))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.timestamp").exists())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.error").value("Forbidden"))
                .andExpect(jsonPath("$.message").value("Forbidden"))
                .andExpect(jsonPath("$.path").value("/admin/active-users"));
    }

    @Test
    void adminActiveUsers_adminUserReturns200() throws Exception {
        when(jwtUtil.validateToken("admin-token")).thenReturn(true);
        when(userSessionService.isSessionActive("admin-token")).thenReturn(true);
        when(jwtUtil.extractUsername("admin-token")).thenReturn("rootadmin");
        when(userDetailsService.loadUserByUsername("rootadmin"))
                .thenReturn(new User(
                        "rootadmin",
                        "encoded",
                        List.of(new SimpleGrantedAuthority("ROLE_ADMIN"))
                ));
        when(userSessionService.getActiveUsers())
                .thenReturn(List.of(new ActiveUserSessionResponse("alice", 1, LocalDateTime.now())));

        mockMvc.perform(get("/admin/active-users")
                        .header("Authorization", "Bearer admin-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].username").value("alice"))
                .andExpect(jsonPath("$[0].activeSessionCount").value(1));
    }

    @Test
    void publicAuthAndHealthEndpoints_remainAccessible() throws Exception {
        mockMvc.perform(get("/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));

        when(authService.authenticateUser(any())).thenReturn(new LoginResponse("jwt-123"));

        mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "username": "alice",
                                  "password": "Password123"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").value("jwt-123"));

        mockMvc.perform(post("/auth/logout"))
                .andExpect(status().isNoContent());
    }

    @Test
    void protectedEndpoints_remainProtectedWithoutJwt() throws Exception {
        mockMvc.perform(get("/budget/current"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.error").value("Unauthorized"))
                .andExpect(jsonPath("$.message").value("Unauthorized"))
                .andExpect(jsonPath("$.path").value("/budget/current"));

        mockMvc.perform(get("/budget/status"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.error").value("Unauthorized"))
                .andExpect(jsonPath("$.message").value("Unauthorized"))
                .andExpect(jsonPath("$.path").value("/budget/status"));
    }

    @Test
    void h2Console_notPermittedWhenDisabled() throws Exception {
        mockMvc.perform(get("/h2-console/"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.path").value("/h2-console/"));
    }
}
