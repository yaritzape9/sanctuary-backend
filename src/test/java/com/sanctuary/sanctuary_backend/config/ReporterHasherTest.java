package com.sanctuary.sanctuary_backend.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ReporterHasherTest {

    private static final String SECRET = "reporter-hash-test-secret-at-least-32-chars";
    private static final String USER_ID = "4f1c2a9e-7b3d-4e8a-9c21-5d6f7a8b9c0d";

    private final ReporterHasher hasher = new ReporterHasher(SECRET);

    @Test
    void sameUser_alwaysGetsTheSameHash() {
        assertThat(hasher.hash(USER_ID)).isEqualTo(new ReporterHasher(SECRET).hash(USER_ID));
    }

    @Test
    void differentUsers_getDifferentHashes() {
        assertThat(hasher.hash(USER_ID)).isNotEqualTo(hasher.hash("another-user-id"));
    }

    @Test
    void differentSecret_givesADifferentHash() {
        ReporterHasher other = new ReporterHasher("a-different-secret-also-32-chars-long");
        assertThat(other.hash(USER_ID)).isNotEqualTo(hasher.hash(USER_ID));
    }

    @Test
    void hashIs64HexCharsAndHoldsNoPartOfTheId() {
        String hash = hasher.hash(USER_ID);

        assertThat(hash).matches("[0-9a-f]{64}");
        for (String part : USER_ID.split("-")) {
            assertThat(hash).doesNotContain(part);
        }
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   ", "only-31-characters-long-secret!"})
    void missingOrShortSecret_failsWithoutEchoingIt(String secret) {
        assertThatThrownBy(() -> new ReporterHasher(secret))
            .isInstanceOf(IllegalStateException.class)
            .hasMessage("REPORTER_HASH_SECRET must be set (at least 32 characters)");
    }
}
