package com.kavyanjali.smartexpense.controller;

import com.kavyanjali.smartexpense.dto.BudgetResponseDto;
import com.kavyanjali.smartexpense.enums.BudgetStatus;
import com.kavyanjali.smartexpense.exception.GlobalExceptionHandler;
import com.kavyanjali.smartexpense.exception.ResourceNotFoundException;
import com.kavyanjali.smartexpense.service.BudgetService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;
import java.util.Collections;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class BudgetControllerTest {

    @Mock
    private BudgetService budgetService;

    @InjectMocks
    private BudgetController budgetController;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(budgetController)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();

        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("alice", null, Collections.emptyList())
        );
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void getSpendingStatus_returnsOkWithBudgetContract() throws Exception {
        BudgetResponseDto dto = new BudgetResponseDto(
                2026, 12,
                new BigDecimal("1000.00"),
                new BigDecimal("850.00"),
                new BigDecimal("150.00"),
                new BigDecimal("85.00"),
                BudgetStatus.WARNING
        );
        when(budgetService.getSpendingStatus("alice")).thenReturn(dto);

        mockMvc.perform(get("/budget/status"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.year").value(2026))
                .andExpect(jsonPath("$.month").value(12))
                .andExpect(jsonPath("$.monthlyLimit").value(1000.00))
                .andExpect(jsonPath("$.totalSpent").value(850.00))
                .andExpect(jsonPath("$.remaining").value(150.00))
                .andExpect(jsonPath("$.spentPercentage").value(85.00))
                .andExpect(jsonPath("$.status").value("WARNING"));
    }

    @Test
    void getCurrentBudget_missingBudgetReturns404() throws Exception {
        when(budgetService.getCurrentBudget("alice"))
                .thenThrow(new ResourceNotFoundException("No budget set for current month."));

        mockMvc.perform(get("/budget/current"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.error").value("Resource Not Found"))
                .andExpect(jsonPath("$.message").value("No budget set for current month."))
                .andExpect(jsonPath("$.path").value("/budget/current"));
    }

    @Test
    void setBudget_returnsOkForRequestedYearAndMonth() throws Exception {
        BudgetResponseDto dto = new BudgetResponseDto(
                2025, 3,
                new BigDecimal("1500.00"),
                new BigDecimal("0"),
                new BigDecimal("1500.00"),
                new BigDecimal("0.00"),
                BudgetStatus.SAFE
        );
        when(budgetService.setOrUpdateBudget(eq("alice"), any())).thenReturn(dto);

        mockMvc.perform(post("/budget")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "year": 2025,
                                  "month": 3,
                                  "monthlyLimit": 1500.00
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.year").value(2025))
                .andExpect(jsonPath("$.month").value(3))
                .andExpect(jsonPath("$.monthlyLimit").value(1500.00))
                .andExpect(jsonPath("$.status").value("SAFE"));
    }
}

