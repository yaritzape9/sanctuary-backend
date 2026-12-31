package com.sanctuary.sanctuary_backend.util;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

class CoordinatesTest {

    @ParameterizedTest
    @CsvSource({
        "37.774929, 37.775",
        "-122.419416, -122.419",
        "-122.419616, -122.42",
        "40.7, 40.7",           // already coarse
        "0.0004, 0",
        "89.99999, 90",         // stays in range at the limits
        "-90, -90",
        "180, 180",
        "-179.99999, -180"
    })
    void round_keepsThreeDecimals(double exact, double rounded) {
        assertThat(Coordinates.round(exact)).isEqualTo(rounded);
    }

    @Test
    void round_null_staysNull() {
        assertThat(Coordinates.round(null)).isNull();
    }
}
