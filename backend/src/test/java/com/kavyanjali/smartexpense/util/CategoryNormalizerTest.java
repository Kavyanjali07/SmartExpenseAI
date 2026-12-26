package com.kavyanjali.smartexpense.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class CategoryNormalizerTest {

    @Test
    void normalize_handlesSingleAndMultiWordCategories() {
        assertEquals("Food", CategoryNormalizer.normalize("food"));
        assertEquals("Food", CategoryNormalizer.normalize("FOOD"));
        assertEquals("Food", CategoryNormalizer.normalize("  fOoD  "));
        assertEquals("Dining Out", CategoryNormalizer.normalize("  dining   OUT  "));
        assertEquals("Public Transport", CategoryNormalizer.normalize("public\ttransport"));
    }

    @Test
    void normalize_returnsNullForNullOrBlankInput() {
        assertNull(CategoryNormalizer.normalize(null));
        assertNull(CategoryNormalizer.normalize(""));
        assertNull(CategoryNormalizer.normalize("   \t  "));
    }
}

