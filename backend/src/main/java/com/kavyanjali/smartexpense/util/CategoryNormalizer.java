package com.kavyanjali.smartexpense.util;

import java.util.Locale;

/**
 * Shared category normalization utility for manual and CSV-imported expenses.
 *
 * Trims surrounding whitespace, collapses internal whitespace, and converts each
 * word to Title Case using {@link Locale#ROOT} so identical categories match
 * consistently in analytics and dashboards.
 */
public final class CategoryNormalizer {

    private CategoryNormalizer() {
    }

    /**
     * Normalizes a raw category string.
     *
     * @param rawCategory input category value
     * @return normalized Title Case category, or {@code null} if input is null or blank
     */
    public static String normalize(String rawCategory) {
        if (rawCategory == null) {
            return null;
        }

        String trimmed = rawCategory.trim();
        if (trimmed.isEmpty()) {
            return null;
        }

        String[] words = trimmed.split("\\s+");
        StringBuilder normalized = new StringBuilder(trimmed.length());

        for (int i = 0; i < words.length; i++) {
            if (i > 0) {
                normalized.append(' ');
            }
            String word = words[i].toLowerCase(Locale.ROOT);
            normalized.append(Character.toUpperCase(word.charAt(0)));
            if (word.length() > 1) {
                normalized.append(word.substring(1));
            }
        }

        return normalized.toString();
    }
}

