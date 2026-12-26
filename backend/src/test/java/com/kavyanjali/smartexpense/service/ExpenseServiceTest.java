package com.kavyanjali.smartexpense.service;

import com.kavyanjali.smartexpense.model.Expense;
import com.kavyanjali.smartexpense.model.ExpenseSource;
import com.kavyanjali.smartexpense.model.User;
import com.kavyanjali.smartexpense.repository.ExpenseRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ExpenseServiceTest {

    @Mock
    private ExpenseRepository expenseRepository;

    @InjectMocks
    private ExpenseService expenseService;

    private User testUser;

    @BeforeEach
    void setUp() {
        testUser = new User();
        testUser.setId(10L);
        testUser.setUsername("alice");
    }

    @Test
    void createExpense_normalizesCategoryWithWhitespaceAndMultiWord() {
        Expense expense = new Expense(
                new BigDecimal("45.50"),
                "  dining   OUT ",
                "Lunch",
                LocalDate.of(2026, 5, 10),
                ExpenseSource.MANUAL
        );
        when(expenseRepository.save(any(Expense.class))).thenAnswer(inv -> inv.getArgument(0));

        Expense saved = expenseService.createExpense(expense, testUser);

        assertEquals("Dining Out", saved.getCategory());
        assertEquals(testUser, saved.getUser());
    }

    @Test
    void createExpense_rejectsNullAndEmptyCategoriesSafely() {
        Expense nullCategory = new Expense(
                new BigDecimal("10.00"),
                null,
                "Coffee",
                LocalDate.of(2026, 5, 10),
                ExpenseSource.MANUAL
        );
        Expense emptyCategory = new Expense(
                new BigDecimal("10.00"),
                "   ",
                "Coffee",
                LocalDate.of(2026, 5, 10),
                ExpenseSource.MANUAL
        );

        assertThrows(IllegalArgumentException.class, () -> expenseService.createExpense(nullCategory, testUser));
        assertThrows(IllegalArgumentException.class, () -> expenseService.createExpense(emptyCategory, testUser));
        verify(expenseRepository, never()).save(any());
    }
}

