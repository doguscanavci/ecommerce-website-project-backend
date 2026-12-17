package com.bandage.ecommerce.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.data.domain.Sort;

import static org.assertj.core.api.Assertions.assertThat;

class ProductServiceTest {

    private static final Sort DEFAULT_SORT = Sort.by(Sort.Order.desc("sellCount"), Sort.Order.asc("id"));

    @ParameterizedTest
    @NullSource
    void missingLimitUsesDefaultPageSize(Integer limit) {
        assertThat(ProductService.resolvePageSize(limit)).isEqualTo(25);
    }

    @ParameterizedTest(name = "limit {0} -> page size {1}")
    @CsvSource({
            "10, 10",
            "100, 100",
            "101, 100",
            "100000, 100",
            // zero and negative limits fall back to the default (unchanged behavior)
            "0, 25",
            "-5, 25"
    })
    void limitIsCappedAt100(int limit, int expectedPageSize) {
        assertThat(ProductService.resolvePageSize(limit)).isEqualTo(expectedPageSize);
    }

    @Test
    void missingSortIsSellCountDescThenId() {
        assertThat(ProductService.buildSort(null)).isEqualTo(DEFAULT_SORT);
    }

    @ParameterizedTest(name = "sort \"{0}\" -> default")
    @ValueSource(strings = {"", "   ", "name:asc", "sellCount", "unknown:desc"})
    void blankOrUnknownSortFallsBackToDefault(String sort) {
        assertThat(ProductService.buildSort(sort)).isEqualTo(DEFAULT_SORT);
    }

    @ParameterizedTest(name = "sort \"{0}\" -> {1} {2}, id ASC")
    @CsvSource({
            "price:asc, price, ASC",
            "price:desc, price, DESC",
            "rating:asc, rating, ASC",
            "rating:desc, rating, DESC",
            // no direction means ascending
            "price, price, ASC",
            "rating, rating, ASC"
    })
    void knownFieldUsesItsDirectionThenId(String sort, String field, Sort.Direction direction) {
        assertThat(ProductService.buildSort(sort))
                .isEqualTo(Sort.by(new Sort.Order(direction, field), Sort.Order.asc("id")));
    }

    // ---- cacheKey: equivalent requests share a key, different results get different keys ----

    private static String key(Long categoryId, String sort, Integer limit, Integer offset) {
        return ProductService.cacheKey(categoryId, sort, limit, offset);
    }

    @Test
    void cacheKeyWithoutParamsIsAllCategoriesFirstPageOf25() {
        assertThat(key(null, null, null, null))
                .startsWith("call:s")
                .endsWith(":p0:n25");
    }

    @Test
    void cacheKeyUsesThePageNumberNotTheRawOffset() {
        String firstPage = key(null, null, 25, 0);

        assertThat(key(null, null, 25, 24)).isEqualTo(firstPage);
        assertThat(key(null, null, 25, 25)).isNotEqualTo(firstPage);
        assertThat(key(null, null, 25, -10)).isEqualTo(firstPage);
        assertThat(key(null, null, 25, null)).isEqualTo(firstPage);
    }

    @Test
    void cacheKeyUsesTheResolvedPageSize() {
        String defaultSize = key(null, null, null, 0);

        assertThat(defaultSize).endsWith(":n25");
        assertThat(key(null, null, 0, 0)).isEqualTo(defaultSize);
        assertThat(key(null, null, -5, 0)).isEqualTo(defaultSize);
        assertThat(key(null, null, 1000, 0)).endsWith(":n100");
    }

    @Test
    void cacheKeyIsTheSameForEquivalentSorts() {
        String priceAsc = key(null, "price", null, null);

        assertThat(key(null, "price:asc", null, null)).isEqualTo(priceAsc);
        assertThat(key(null, "price:desc", null, null)).isNotEqualTo(priceAsc);

        String defaultSort = key(null, null, null, null);
        assertThat(key(null, "", null, null)).isEqualTo(defaultSort);
        assertThat(key(null, "bilinmeyen:asc", null, null)).isEqualTo(defaultSort);
    }

    @Test
    void cacheKeyFieldNameIsCaseSensitiveLikeBuildSort() {
        // buildSort matches "price" / "rating" case-sensitively, so "PRICE:ASC" is an unknown field
        // and gets the default sort (and key); the direction part alone is case-insensitive.
        assertThat(key(null, "PRICE:ASC", null, null)).isEqualTo(key(null, null, null, null));
        assertThat(key(null, "price:ASC", null, null)).isEqualTo(key(null, "price", null, null));
    }

    @Test
    void cacheKeyDiffersPerCategory() {
        assertThat(key(3L, null, null, null)).isNotEqualTo(key(null, null, null, null));
        assertThat(key(3L, null, null, null)).isNotEqualTo(key(4L, null, null, null));
    }
}
