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
}
