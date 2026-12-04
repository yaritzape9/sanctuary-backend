package com.sanctuary.sanctuary_backend.service;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class SmsHistoryCleanupTest {

    private static final Instant NOW = Instant.parse("2026-12-03T03:00:00Z");
    private static final Instant SEVEN_DAYS_AGO = Instant.parse("2026-11-26T03:00:00Z");
    private static final String PHONE = "+12125550111";

    private final SmsHistory smsHistory = mock(SmsHistory.class);
    private final SmsHistoryCleanup cleanup =
        new SmsHistoryCleanup(smsHistory, 7, Clock.fixed(NOW, ZoneOffset.UTC));

    private final ListAppender<ILoggingEvent> appender = new ListAppender<>();
    private final Logger logger = (Logger) LoggerFactory.getLogger(SmsHistoryCleanup.class);

    @BeforeEach
    void startCapture() {
        appender.start();
        logger.addAppender(appender);
    }

    @AfterEach
    void stopCapture() {
        logger.detachAppender(appender);
        appender.stop();
    }

    @Test
    void deletesEveryMessageOlderThanSevenDays() {
        when(smsHistory.idsCreatedBefore(SEVEN_DAYS_AGO)).thenReturn(List.of("SM1", "SM2"));

        int deleted = cleanup.deleteOldMessages();

        assertThat(deleted).isEqualTo(2);
        verify(smsHistory).delete("SM1");
        verify(smsHistory).delete("SM2");
    }

    @Test
    void oneFailedDelete_doesNotStopTheRest() {
        when(smsHistory.idsCreatedBefore(any())).thenReturn(List.of("SM1", "SM2", "SM3"));
        doThrow(new RuntimeException("Cannot delete message " + PHONE)).when(smsHistory).delete("SM2");

        int deleted = cleanup.deleteOldMessages();

        assertThat(deleted).isEqualTo(2);
        verify(smsHistory).delete("SM3");
    }

    @Test
    void listingFails_returnsZeroWithoutThrowing() {
        when(smsHistory.idsCreatedBefore(any())).thenThrow(new RuntimeException("Twilio down " + PHONE));

        assertThat(cleanup.deleteOldMessages()).isZero();
        verify(smsHistory, never()).delete(any());
    }

    @Test
    void logsHoldNoMessageIdOrErrorText() {
        when(smsHistory.idsCreatedBefore(any())).thenReturn(List.of("SM1", "SM2"));
        doThrow(new RuntimeException("The 'To' number " + PHONE + " is invalid")).when(smsHistory).delete("SM1");

        cleanup.deleteOldMessages();

        assertThat(appender.list).isNotEmpty();
        for (ILoggingEvent event : appender.list) {
            String text = event.getFormattedMessage();
            assertThat(text).doesNotContain(PHONE).doesNotContain("SM1").doesNotContain("SM2");
            assertThat(event.getThrowableProxy()).isNull();
        }
    }
}
