package com.sanctuary.sanctuary_backend.logging;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Proves the safety net in src/main/resources/logback.xml: whatever a log line contains,
 * emails and US phone numbers are masked in the printed output, including stack traces.
 * Runs without Spring or Postgres (logback loads logback.xml on its own).
 */
@ExtendWith(OutputCaptureExtension.class)
class LogMaskingTest {

    private static final Logger log = LoggerFactory.getLogger(LogMaskingTest.class);

    @Test
    void masksEmailsInMessages(CapturedOutput output) {
        log.info("lookup for Someone.Name+tag@Example.co.uk failed");

        assertThat(output.getOut())
            .contains("lookup for [email] failed")
            .doesNotContain("Example.co.uk")
            .doesNotContain("Someone.Name");
    }

    @Test
    void masksEveryTypedPhoneFormat(CapturedOutput output) {
        String[] phones = {
            "+12125550111", "12125550111", "2125550111",
            "(212) 555-0111", "212-555-0111", "212.555.0111", "+1 212 555 0111"
        };
        for (String phone : phones) {
            log.info("sms to {} failed", phone);
        }

        String out = output.getOut();
        assertThat(out).doesNotContain("555-0111").doesNotContain("5550111").doesNotContain("555 0111");
        assertThat(out.split("sms to \\[phone\\] failed", -1)).hasSize(phones.length + 1);
    }

    @Test
    void masksTheExceptionMessageAndPrintsTheStackTraceOnce(CapturedOutput output) {
        Exception ex = new IllegalStateException(
            "duplicate key value violates unique constraint: Key (email)=(victim@example.com) already exists");

        log.error("Unhandled exception at [/api/auth/register]", ex);

        String out = output.getOut();
        assertThat(out)
            .doesNotContain("victim@example.com")
            .contains("Key (email)=([email]) already exists")
            .contains("at com.sanctuary.sanctuary_backend.logging.LogMaskingTest");
        // Printed once: logback must not append its own unmasked copy of the trace
        assertThat(out.split("java.lang.IllegalStateException", -1)).hasSize(2);
    }

    @Test
    void leavesIdsAndPathsIntact(CapturedOutput output) {
        String uuid = "550e8400-e29b-41d4-a716-446655440000";

        log.info("Contact {} deleted at [/api/contacts/{}] on port 8080", uuid, uuid);

        assertThat(output.getOut())
            .contains("Contact " + uuid + " deleted at [/api/contacts/" + uuid + "] on port 8080")
            .doesNotContain("[phone]")
            .doesNotContain("[email]");
    }
}
