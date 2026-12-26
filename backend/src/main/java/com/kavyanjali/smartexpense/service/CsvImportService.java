package com.kavyanjali.smartexpense.service;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.*;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import com.kavyanjali.smartexpense.dto.CsvImportResponse;
import com.kavyanjali.smartexpense.model.Expense;
import com.kavyanjali.smartexpense.model.ExpenseSource;
import com.kavyanjali.smartexpense.model.User;
import com.kavyanjali.smartexpense.repository.ExpenseRepository;
import com.kavyanjali.smartexpense.util.CategoryNormalizer;

import com.opencsv.CSVReader;
import com.opencsv.exceptions.CsvException;

@Service
public class CsvImportService {

    private static final Logger logger =
            LoggerFactory.getLogger(CsvImportService.class);

    private static final int MAX_SOURCE_REFERENCE_LENGTH = 100;
    private static final int MAX_CATEGORY_LENGTH = 50;
    private static final int MAX_DESCRIPTION_LENGTH = 255;

    private final ExpenseRepository expenseRepository;
    private final UserService userService;

    public CsvImportService(
            ExpenseRepository expenseRepository,
            UserService userService) {

        this.expenseRepository = expenseRepository;
        this.userService = userService;
    }

    @Transactional
    public CsvImportResponse importExpenses(MultipartFile file, String username) {

        logger.info("Starting CSV import for user: {}", username);

        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("CSV file is empty");
        }

        User user = userService.getUserByUsername(username);

        CsvImportResponse response = new CsvImportResponse();

        List<Expense> parsedExpenses = new ArrayList<>();
        List<String> sourceReferences = new ArrayList<>();

        int totalRows = 0;
        int skippedRows = 0;

        try (CSVReader csvReader =
                     new CSVReader(
                             new BufferedReader(
                                     new InputStreamReader(file.getInputStream())))) {

            List<String[]> rows = csvReader.readAll();

            if (rows.isEmpty()) {
                throw new IllegalArgumentException("CSV file is empty");
            }

            boolean headerSkipped = false;
            int rowNumber = 0;

            for (String[] row : rows) {

                rowNumber++;

                if (!headerSkipped) {
                    headerSkipped = true;
                    continue;
                }

                totalRows++;

                try {

                    Expense expense =
                            parseRow(row, rowNumber, user, file.getOriginalFilename());

                    parsedExpenses.add(expense);
                    sourceReferences.add(expense.getSourceReference());

                } catch (Exception e) {

                    skippedRows++;
                    response.addError("Row " + rowNumber + ": " + e.getMessage());
                }
            }

            Set<String> existingSet = sourceReferences.isEmpty()
                    ? Collections.emptySet()
                    : new HashSet<>(expenseRepository.findExistingSourceReferencesByUserId(
                            user.getId(), sourceReferences));

            Set<String> seenInBatch = new HashSet<>();
            List<Expense> filteredExpenses = new ArrayList<>();
            for (Expense expense : parsedExpenses) {
                String ref = expense.getSourceReference();
                if (!existingSet.contains(ref) && seenInBatch.add(ref)) {
                    filteredExpenses.add(expense);
                }
            }

            if (!filteredExpenses.isEmpty()) {
                expenseRepository.saveAll(filteredExpenses);
            }

            int duplicateRows = parsedExpenses.size() - filteredExpenses.size();

            response.setTotalRows(totalRows);
            response.setInsertedRows(filteredExpenses.size());
            response.setSkippedRows(skippedRows + duplicateRows);

            logger.info(
                    "CSV import finished user={} total={} inserted={} skipped={}",
                    username,
                    response.getTotalRows(),
                    response.getInsertedRows(),
                    response.getSkippedRows());

        } catch (IOException | CsvException e) {

            logger.error("CSV import failed", e);
            throw new IllegalArgumentException("Failed to process CSV file");
        }

        return response;
    }

    private Expense parseRow(
            String[] row,
            int rowNumber,
            User user,
            String filename) {

        if (row == null || row.length < 4) {
            throw new IllegalArgumentException("Invalid column count");
        }

        String rawAmount = row[0] == null ? "" : row[0].trim();
        if (rawAmount.isEmpty()) {
            throw new IllegalArgumentException("Amount is required");
        }

        BigDecimal amount;
        try {
            amount = new BigDecimal(rawAmount);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Invalid amount: " + rawAmount);
        }

        if (amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Amount must be > 0");
        }

        String category = CategoryNormalizer.normalize(row[1]);
        if (category == null) {
            throw new IllegalArgumentException("Category is required");
        }
        if (category.length() > MAX_CATEGORY_LENGTH) {
            throw new IllegalArgumentException("Category must not exceed " + MAX_CATEGORY_LENGTH + " characters");
        }

        String description = row[2] == null ? "" : row[2].trim();
        if (description.length() > MAX_DESCRIPTION_LENGTH) {
            throw new IllegalArgumentException("Description must not exceed " + MAX_DESCRIPTION_LENGTH + " characters");
        }

        String rawDate = row[3] == null ? "" : row[3].trim();
        if (rawDate.isEmpty()) {
            throw new IllegalArgumentException("Expense date is required");
        }

        LocalDate date;
        try {
            date = LocalDate.parse(rawDate);
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("Invalid expense date: " + rawDate);
        }

        Expense expense = new Expense();

        expense.setAmount(amount);
        expense.setCategory(category);
        expense.setDescription(description.isEmpty() ? null : description);
        expense.setExpenseDate(date);
        expense.setSourceType(ExpenseSource.CSV);
        expense.setUser(user);

        expense.setSourceReference(
                generateSourceReference(
                        user.getUsername(),
                        filename,
                        rowNumber));

        return expense;
    }

    private String generateSourceReference(
            String username,
            String filename,
            int rowNumber) {

        String safeFilename = (filename == null || filename.isBlank())
                ? "upload"
                : filename.trim().replaceAll("\\W+", "_");
        if (safeFilename.isEmpty()) {
            safeFilename = "upload";
        }

        String prefix = username + "_";
        String suffix = "_" + rowNumber;
        int maxFilenameLen = MAX_SOURCE_REFERENCE_LENGTH - prefix.length() - suffix.length();
        if (maxFilenameLen > 0 && safeFilename.length() > maxFilenameLen) {
            safeFilename = safeFilename.substring(0, maxFilenameLen);
        }

        return prefix + safeFilename + suffix;
    }
}