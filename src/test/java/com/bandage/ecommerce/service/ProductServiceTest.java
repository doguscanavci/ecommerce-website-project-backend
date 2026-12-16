package com.bandage.ecommerce.service;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullSource;

import static org.assertj.core.api.Assertions.assertThat;

class ProductServiceTest {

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
}
