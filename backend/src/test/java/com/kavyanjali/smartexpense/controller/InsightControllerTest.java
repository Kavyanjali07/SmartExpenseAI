package com.kavyanjali.smartexpense.controller;

import com.kavyanjali.smartexpense.dto.InsightDto;
import com.kavyanjali.smartexpense.exception.GlobalExceptionHandler;
import com.kavyanjali.smartexpense.exception.UnauthorizedOperationException;
import com.kavyanjali.smartexpense.service.insight.InsightOrchestratorService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.Collections;
import java.util.List;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class InsightControllerTest {

    @Mock
    private InsightOrchestratorService insightOrchestratorService;

    @InjectMocks
    private InsightController insightController;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(insightController)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
        SecurityContextHolder.clearContext();
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void getInsights_withoutAuthenticationReturns401WithErrorResponse() throws Exception {
        mockMvc.perform(get("/insights/monthly"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.timestamp").exists())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.error").value("Unauthorized"))
                .andExpect(jsonPath("$.message").value("Unauthorized"))
                .andExpect(jsonPath("$.path").value("/insights/monthly"));
    }

    @Test
    void getInsights_propagatesUnauthorizedOperationExceptionAs403() throws Exception {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("alice", null, Collections.emptyList())
        );
        when(insightOrchestratorService.generateInsights("alice"))
                .thenThrow(new UnauthorizedOperationException("view", "insights"));

        mockMvc.perform(get("/insights/monthly"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.timestamp").exists())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.error").value("Forbidden"))
                .andExpect(jsonPath("$.message").value("You are not authorized to view this insights"))
                .andExpect(jsonPath("$.path").value("/insights/monthly"));
    }

    @Test
    void getInsights_returnsOkListForAuthenticatedUser() throws Exception {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("alice", null, Collections.emptyList())
        );
        when(insightOrchestratorService.generateInsights("alice"))
                .thenReturn(List.of(new InsightDto("spending_summary", "You've spent ₹500 this month")));

        mockMvc.perform(get("/insights/monthly"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].type").value("spending_summary"))
                .andExpect(jsonPath("$[0].message").value("You've spent ₹500 this month"));
    }
}

