package com.kavyanjali.smartexpense.service;

import com.kavyanjali.smartexpense.dto.CsvImportResponse;
import com.kavyanjali.smartexpense.model.Expense;
import com.kavyanjali.smartexpense.model.ExpenseSource;
import com.kavyanjali.smartexpense.model.User;
import com.kavyanjali.smartexpense.repository.ExpenseRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CsvImportServiceTest {

    @Mock
    private ExpenseRepository expenseRepository;

    @Mock
    private UserService userService;

    @InjectMocks
    private CsvImportService csvImportService;

    private User testUser;

    @BeforeEach
    void setUp() {
        testUser = new User();
        testUser.setId(7L);
        testUser.setUsername("alice");
    }

    @Test
    @SuppressWarnings("unchecked")
    void importExpenses_successfulImportNormalizesCategoriesIdenticallyToManualExpense() {
        String csv = """
                amount,category,description,date
                120.50,  food ,Groceries,2026-04-01
                60.00,dining   OUT,Dinner,2026-04-02
                """;
        MockMultipartFile file = new MockMultipartFile(
                "file", "april.csv", "text/csv", csv.getBytes(StandardCharsets.UTF_8));

        when(userService.getUserByUsername("alice")).thenReturn(testUser);
        when(expenseRepository.findExistingSourceReferencesByUserId(eq(7L), anyList()))
                .thenReturn(Collections.emptyList());

        CsvImportResponse response = csvImportService.importExpenses(file, "alice");

        assertEquals(2, response.getTotalRows());
        assertEquals(2, response.getInsertedRows());
        assertEquals(0, response.getSkippedRows());
        assertTrue(response.getErrors().isEmpty());

        ArgumentCaptor<List<Expense>> captor = ArgumentCaptor.forClass(List.class);
        verify(expenseRepository).saveAll(captor.capture());
        List<Expense> savedCsv = captor.getValue();
        assertEquals(2, savedCsv.size());
        assertEquals("Food", savedCsv.get(0).getCategory());
        assertEquals("Dining Out", savedCsv.get(1).getCategory());
        assertEquals("alice_april_csv_2", savedCsv.get(0).getSourceReference());
        assertEquals(ExpenseSource.CSV, savedCsv.get(0).getSourceType());

        // Verify manual creation produces identical category values
        ExpenseService manualService = new ExpenseService(expenseRepository);
        when(expenseRepository.save(any(Expense.class))).thenAnswer(inv -> inv.getArgument(0));
        Expense manual = manualService.createExpense(
                new Expense(new BigDecimal("15.00"), "DINING out", "Cafe", LocalDate.of(2026, 4, 2), ExpenseSource.MANUAL),
                testUser
        );
        assertEquals(savedCsv.get(1).getCategory(), manual.getCategory());
    }

    @Test
    void importExpenses_headerOnlyOrAllInvalidRowsSkipsRepositoryLookup() {
        String headerOnlyCsv = "amount,category,description,date\n";
        MockMultipartFile file = new MockMultipartFile(
                "file", "empty_rows.csv", "text/csv", headerOnlyCsv.getBytes(StandardCharsets.UTF_8));

        when(userService.getUserByUsername("alice")).thenReturn(testUser);

        CsvImportResponse response = csvImportService.importExpenses(file, "alice");

        assertEquals(0, response.getTotalRows());
        assertEquals(0, response.getInsertedRows());
        assertEquals(0, response.getSkippedRows());
        verify(expenseRepository, never()).findExistingSourceReferencesByUserId(any(), anyList());
        verify(expenseRepository, never()).saveAll(anyList());
    }

    @Test
    @SuppressWarnings("unchecked")
    void importExpenses_handlesNullFilenameWithoutNpe() {
        String csv = """
                amount,category,description,date
                25.00,travel,Bus ticket,2026-04-03
                """;
        MockMultipartFile file = new MockMultipartFile(
                "file", null, "text/csv", csv.getBytes(StandardCharsets.UTF_8));

        when(userService.getUserByUsername("alice")).thenReturn(testUser);
        when(expenseRepository.findExistingSourceReferencesByUserId(eq(7L), anyList()))
                .thenReturn(Collections.emptyList());

        CsvImportResponse response = csvImportService.importExpenses(file, "alice");

        assertEquals(1, response.getTotalRows());
        assertEquals(1, response.getInsertedRows());
        assertEquals(0, response.getSkippedRows());

        ArgumentCaptor<List<Expense>> captor = ArgumentCaptor.forClass(List.class);
        verify(expenseRepository).saveAll(captor.capture());
        assertEquals("alice_upload_2", captor.getValue().get(0).getSourceReference());
        assertEquals("Travel", captor.getValue().get(0).getCategory());
    }

    @Test
    void importExpenses_emptyCsvThrowsIllegalArgumentException() {
        MockMultipartFile emptyFile = new MockMultipartFile(
                "file", "empty.csv", "text/csv", new byte[0]);

        IllegalArgumentException ex = assertThrows(
                IllegalArgumentException.class,
                () -> csvImportService.importExpenses(emptyFile, "alice")
        );
        assertEquals("CSV file is empty", ex.getMessage());
        verify(expenseRepository, never()).saveAll(anyList());
    }

    @Test
    void importExpenses_skipsInvalidAmountsDatesAndMissingCategories() {
        String csv = """
                amount,category,description,date
                not-a-number,food,Bad amount,2026-04-01
                -10.00,food,Negative,2026-04-01
                50.00,   ,Blank category,2026-04-01
                50.00,food,Bad date,04/01/2026
                50.00,food
                """;
        MockMultipartFile file = new MockMultipartFile(
                "file", "invalid.csv", "text/csv", csv.getBytes(StandardCharsets.UTF_8));

        when(userService.getUserByUsername("alice")).thenReturn(testUser);

        CsvImportResponse response = csvImportService.importExpenses(file, "alice");

        assertEquals(5, response.getTotalRows());
        assertEquals(0, response.getInsertedRows());
        assertEquals(5, response.getSkippedRows());
        assertEquals(5, response.getErrors().size());
        verify(expenseRepository, never()).findExistingSourceReferencesByUserId(any(), anyList());
        verify(expenseRepository, never()).saveAll(anyList());
    }

    @Test
    @SuppressWarnings("unchecked")
    void importExpenses_skipsExistingDuplicatesForSameUser() {
        String csv = """
                amount,category,description,date
                100.00,food,Existing row,2026-04-01
                200.00,rent,New row,2026-04-02
                """;
        MockMultipartFile file = new MockMultipartFile(
                "file", "monthly.csv", "text/csv", csv.getBytes(StandardCharsets.UTF_8));

        when(userService.getUserByUsername("alice")).thenReturn(testUser);
        when(expenseRepository.findExistingSourceReferencesByUserId(
                eq(7L), eq(List.of("alice_monthly_csv_2", "alice_monthly_csv_3"))))
                .thenReturn(List.of("alice_monthly_csv_2"));

        CsvImportResponse response = csvImportService.importExpenses(file, "alice");

        assertEquals(2, response.getTotalRows());
        assertEquals(1, response.getInsertedRows());
        assertEquals(1, response.getSkippedRows());
        assertTrue(response.getErrors().isEmpty());

        ArgumentCaptor<List<Expense>> captor = ArgumentCaptor.forClass(List.class);
        verify(expenseRepository).saveAll(captor.capture());
        assertEquals(1, captor.getValue().size());
        assertEquals("alice_monthly_csv_3", captor.getValue().get(0).getSourceReference());
        assertEquals("Rent", captor.getValue().get(0).getCategory());
    }
}

