package com.sanctuary.sanctuary_backend.service;

import java.time.Instant;
import java.util.List;

/**
 * The SMS provider's stored message history. Kept separate from Twilio so the
 * cleanup job can be tested without calling it. Only message IDs come back:
 * never a phone number or a message body.
 */
public interface SmsHistory {
    List<String> idsCreatedBefore(Instant cutoff);

    void delete(String messageId);
}
