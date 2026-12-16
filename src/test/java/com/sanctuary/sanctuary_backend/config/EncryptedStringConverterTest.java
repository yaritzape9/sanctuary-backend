package com.sanctuary.sanctuary_backend.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class EncryptedStringConverterTest {

    // Test-only keys: base64 of 32 bytes
    private static final String KEY = Base64.getEncoder().encodeToString(
        "contact-encryption-test-key-32b!".getBytes());
    private static final String OTHER_KEY = Base64.getEncoder().encodeToString(
        "another-contact-test-key-32byte!".getBytes());
    private static final String PHONE = "+12125550111";

    private final EncryptedStringConverter converter = new EncryptedStringConverter(KEY);

    @Test
    void roundTrip_returnsTheOriginal() {
        String stored = converter.convertToDatabaseColumn(PHONE);

        assertThat(converter.convertToEntityAttribute(stored)).isEqualTo(PHONE);
    }

    @Test
    void roundTrip_keepsNonAsciiNames() {
        String name = "Mamá José 妈妈";

        assertThat(converter.convertToEntityAttribute(converter.convertToDatabaseColumn(name)))
            .isEqualTo(name);
    }

    @Test
    void sameValueTwice_looksDifferentEachTime() {
        assertThat(converter.convertToDatabaseColumn(PHONE))
            .isNotEqualTo(converter.convertToDatabaseColumn(PHONE));
    }

    @Test
    void storedValue_isTaggedAndHoldsNoDigitsOfThePhone() {
        String stored = converter.convertToDatabaseColumn(PHONE);

        assertThat(stored).startsWith("v1:");
        assertThat(stored).doesNotContain("2125550111").doesNotContain("5550111");
    }

    @Test
    void nullPassesThrough() {
        assertThat(converter.convertToDatabaseColumn(null)).isNull();
        assertThat(converter.convertToEntityAttribute(null)).isNull();
    }

    @Test
    void tamperedValue_failsWithoutEchoingIt() {
        String stored = converter.convertToDatabaseColumn(PHONE);
        byte[] bytes = Base64.getDecoder().decode(stored.substring(3));
        bytes[bytes.length - 1] ^= 1;
        String tampered = "v1:" + Base64.getEncoder().encodeToString(bytes);

        assertThatThrownBy(() -> converter.convertToEntityAttribute(tampered))
            .isInstanceOf(IllegalStateException.class)
            .hasMessage("Unreadable encrypted value")
            .hasNoCause();
    }

    @Test
    void wrongKey_cannotRead() {
        String stored = new EncryptedStringConverter(OTHER_KEY).convertToDatabaseColumn(PHONE);

        assertThatThrownBy(() -> converter.convertToEntityAttribute(stored))
            .isInstanceOf(IllegalStateException.class)
            .hasMessage("Unreadable encrypted value");
    }

    @ParameterizedTest
    @ValueSource(strings = {PHONE, "v1:", "v1:not base64!", "v1:AAAA", "v2:AAAAAAAAAAAAAAAAAAAAAAAAAAAA"})
    void plainTextOrMalformedValue_failsWithoutEchoingIt(String stored) {
        assertThatThrownBy(() -> converter.convertToEntityAttribute(stored))
            .isInstanceOf(IllegalStateException.class)
            .hasMessage("Unreadable encrypted value")
            .hasNoCause();
    }

    @ParameterizedTest
    @NullAndEmptySource
    // blank, not base64, 31 bytes, 33 bytes
    @ValueSource(strings = {"   ", "not-base64!!", "Y29udGFjdC1lbmNyeXB0aW9uLXRlc3Qta2V5LTMxYg==",
        "Y29udGFjdC1lbmNyeXB0aW9uLXRlc3Qta2V5LTMzYnkh"})
    void missingOrBadKey_failsWithoutEchoingIt(String key) {
        assertThatThrownBy(() -> new EncryptedStringConverter(key))
            .isInstanceOf(IllegalStateException.class)
            .hasMessage("CONTACT_ENCRYPTION_KEY must be set (base64 of 32 random bytes)")
            .hasNoCause();
    }
}
