package com.sanctuary.sanctuary_backend.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

/**
 * Data policy (roadmap 3.15): Twilio keeps every SMS, with the contact's number and the
 * user's GPS link, for months by default. This deletes each one from Twilio once it is
 * older than the retention window (7 days: long enough to check a delivery complaint).
 * Turn off with TWILIO_CLEANUP_ENABLED=false.
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "twilio.cleanup.enabled", havingValue = "true", matchIfMissing = true)
public class SmsHistoryCleanup {

    private final SmsHistory smsHistory;
    private final Duration retention;
    private final Clock clock;

    @Autowired
    public SmsHistoryCleanup(SmsHistory smsHistory,
                             @Value("${twilio.cleanup.retention-days:7}") int retentionDays) {
        this(smsHistory, retentionDays, Clock.systemUTC());
    }

    SmsHistoryCleanup(SmsHistory smsHistory, int retentionDays, Clock clock) {
        this.smsHistory = smsHistory;
        this.retention = Duration.ofDays(retentionDays);
        this.clock = clock;
    }

    /** Daily at 03:00 UTC. Returns how many messages were deleted. */
    @Scheduled(cron = "0 0 3 * * *", zone = "UTC")
    public int deleteOldMessages() {
        Instant cutoff = clock.instant().minus(retention);

        List<String> ids;
        try {
            ids = smsHistory.idsCreatedBefore(cutoff);
        } catch (Exception e) {
            // Class name only: Twilio's error text can include a phone number
            log.error("SMS history cleanup could not list messages: {}", e.getClass().getSimpleName());
            return 0;
        }

        int deleted = 0;
        for (String id : ids) {
            try {
                smsHistory.delete(id);
                deleted++;
            } catch (Exception e) {
                // A message still sending can't be deleted yet; tomorrow's run retries it
                log.warn("SMS history cleanup could not delete a message: {}", e.getClass().getSimpleName());
            }
        }
        log.info("SMS history cleanup: {} deleted, {} failed", deleted, ids.size() - deleted);
        return deleted;
    }
}
