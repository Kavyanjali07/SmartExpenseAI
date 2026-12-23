package com.kavyanjali.smartexpense.service;

import com.kavyanjali.smartexpense.dto.BudgetRequestDto;
import com.kavyanjali.smartexpense.dto.BudgetResponseDto;
import com.kavyanjali.smartexpense.enums.BudgetStatus;
import com.kavyanjali.smartexpense.exception.ResourceNotFoundException;
import com.kavyanjali.smartexpense.model.Budget;
import com.kavyanjali.smartexpense.model.User;
import com.kavyanjali.smartexpense.repository.BudgetRepository;
import com.kavyanjali.smartexpense.repository.ExpenseRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class BudgetServiceTest {

    @Mock
    private BudgetRepository budgetRepository;

    @Mock
    private ExpenseRepository expenseRepository;

    @Mock
    private UserService userService;

    @InjectMocks
    private BudgetService budgetService;

    private User testUser;

    @BeforeEach
    void setUp() {
        testUser = new User();
        testUser.setId(42L);
        testUser.setUsername("alice");
    }

    @Test
    void setOrUpdateBudget_createsNewBudgetForSpecifiedYearAndMonth() {
        BudgetRequestDto request = new BudgetRequestDto();
        request.setYear(2025);
        request.setMonth(3);
        request.setMonthlyLimit(new BigDecimal("1000.00"));

        when(budgetRepository.findByUsernameAndYearAndMonth("alice", 2025, 3))
                .thenReturn(Optional.empty());
        when(budgetRepository.save(any(Budget.class))).thenAnswer(inv -> inv.getArgument(0));
        when(userService.getUserByUsername("alice")).thenReturn(testUser);
        when(expenseRepository.sumAmountByUserIdAndYearAndMonth(42L, 2025, 3))
                .thenReturn(new BigDecimal("500.00"));

        BudgetResponseDto response = budgetService.setOrUpdateBudget("alice", request);

        ArgumentCaptor<Budget> captor = ArgumentCaptor.forClass(Budget.class);
        verify(budgetRepository).save(captor.capture());
        Budget saved = captor.getValue();
        assertEquals("alice", saved.getUsername());
        assertEquals(2025, saved.getYear());
        assertEquals(3, saved.getMonth());
        assertEquals(new BigDecimal("1000.00"), saved.getMonthlyLimit());

        assertEquals(2025, response.getYear());
        assertEquals(3, response.getMonth());
        assertEquals(new BigDecimal("1000.00"), response.getMonthlyLimit());
        assertEquals(new BigDecimal("500.00"), response.getTotalSpent());
        assertEquals(new BigDecimal("500.00"), response.getRemaining());
        assertEquals(new BigDecimal("50.00"), response.getSpentPercentage());
        assertEquals(BudgetStatus.SAFE, response.getStatus());
    }

    @Test
    void setOrUpdateBudget_updatesExistingBudgetWithoutCreatingDuplicate() {
        Budget existing = new Budget();
        existing.setUsername("alice");
        existing.setYear(2025);
        existing.setMonth(7);
        existing.setMonthlyLimit(new BigDecimal("800.00"));

        BudgetRequestDto request = new BudgetRequestDto();
        request.setYear(2025);
        request.setMonth(7);
        request.setMonthlyLimit(new BigDecimal("1200.00"));

        when(budgetRepository.findByUsernameAndYearAndMonth("alice", 2025, 7))
                .thenReturn(Optional.of(existing));
        when(budgetRepository.save(existing)).thenReturn(existing);
        when(userService.getUserByUsername("alice")).thenReturn(testUser);
        when(expenseRepository.sumAmountByUserIdAndYearAndMonth(42L, 2025, 7))
                .thenReturn(new BigDecimal("960.00"));

        BudgetResponseDto response = budgetService.setOrUpdateBudget("alice", request);

        verify(budgetRepository, times(1)).save(same(existing));
        assertEquals(new BigDecimal("1200.00"), existing.getMonthlyLimit());
        assertEquals(BudgetStatus.WARNING, response.getStatus());
        assertEquals(new BigDecimal("240.00"), response.getRemaining());
        assertEquals(new BigDecimal("80.00"), response.getSpentPercentage());
    }

    @Test
    void getCurrentBudget_throwsResourceNotFoundWhenMissing() {
        LocalDate now = LocalDate.now();
        when(budgetRepository.findByUsernameAndYearAndMonth("alice", now.getYear(), now.getMonthValue()))
                .thenReturn(Optional.empty());

        ResourceNotFoundException ex = assertThrows(
                ResourceNotFoundException.class,
                () -> budgetService.getCurrentBudget("alice")
        );
        assertEquals("No budget set for current month.", ex.getMessage());
    }

    @Test
    void getSpendingStatus_returnsCurrentBudgetAndHandlesNullAggregation() {
        LocalDate now = LocalDate.now();
        Budget current = new Budget();
        current.setUsername("alice");
        current.setYear(now.getYear());
        current.setMonth(now.getMonthValue());
        current.setMonthlyLimit(new BigDecimal("1000.00"));

        when(budgetRepository.findByUsernameAndYearAndMonth("alice", now.getYear(), now.getMonthValue()))
                .thenReturn(Optional.of(current));
        when(userService.getUserByUsername("alice")).thenReturn(testUser);
        when(expenseRepository.sumAmountByUserIdAndYearAndMonth(42L, now.getYear(), now.getMonthValue()))
                .thenReturn(null);

        BudgetResponseDto response = budgetService.getSpendingStatus("alice");

        assertEquals(now.getYear(), response.getYear());
        assertEquals(now.getMonthValue(), response.getMonth());
        assertEquals(BigDecimal.ZERO, response.getTotalSpent());
        assertEquals(new BigDecimal("1000.00"), response.getRemaining());
        assertEquals(0, BigDecimal.ZERO.compareTo(response.getSpentPercentage()));
        assertEquals(BudgetStatus.SAFE, response.getStatus());
    }

    @Test
    void getSpendingStatus_returnsExceededWhenSpentAboveLimit() {
        LocalDate now = LocalDate.now();
        Budget current = new Budget();
        current.setUsername("alice");
        current.setYear(now.getYear());
        current.setMonth(now.getMonthValue());
        current.setMonthlyLimit(new BigDecimal("500.00"));

        when(budgetRepository.findByUsernameAndYearAndMonth("alice", now.getYear(), now.getMonthValue()))
                .thenReturn(Optional.of(current));
        when(userService.getUserByUsername("alice")).thenReturn(testUser);
        when(expenseRepository.sumAmountByUserIdAndYearAndMonth(42L, now.getYear(), now.getMonthValue()))
                .thenReturn(new BigDecimal("600.00"));

        BudgetResponseDto response = budgetService.getSpendingStatus("alice");

        assertEquals(BudgetStatus.EXCEEDED, response.getStatus());
        assertEquals(new BigDecimal("-100.00"), response.getRemaining());
        assertEquals(new BigDecimal("120.00"), response.getSpentPercentage());
    }

    @Test
    void getSpendingStatus_throwsResourceNotFoundWhenMissing() {
        LocalDate now = LocalDate.now();
        when(budgetRepository.findByUsernameAndYearAndMonth("alice", now.getYear(), now.getMonthValue()))
                .thenReturn(Optional.empty());

        assertThrows(
                ResourceNotFoundException.class,
                () -> budgetService.getSpendingStatus("alice")
        );
    }
}

