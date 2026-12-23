package com.sanctuary.sanctuary_backend.dto;

import com.fasterxml.jackson.databind.node.DoubleNode;
import com.sanctuary.sanctuary_backend.model.Relationship;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A record's generated toString prints every field, so one stray log line would expose a
 * password or phone number. Request records with private fields hide them; list new ones here.
 */
class RequestToStringTest {

    static Stream<Record> requestsHoldingPrivateValues() {
        return Stream.of(
            new LoginRequest("PRIVATE@example.com", "PRIVATE-password"),
            new RegisterRequest("PRIVATE@example.com", "PRIVATE-password"),
            new OAuthSyncRequest("PRIVATE-token"),
            new ContactRequest("PRIVATE-name", "+12125550111", Relationship.PARENT),
            new PanicTriggerRequest(DoubleNode.valueOf(37.7749), DoubleNode.valueOf(-122.4194)));
    }

    @ParameterizedTest
    @MethodSource("requestsHoldingPrivateValues")
    void toString_hidesPrivateValues(Record request) {
        assertThat(request.toString())
            .contains("<hidden>")
            .doesNotContain("PRIVATE", "2125550111", "37.7", "122.4");
    }
}
